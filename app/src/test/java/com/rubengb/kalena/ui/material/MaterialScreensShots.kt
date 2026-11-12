package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.library.LibraryTab
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Test

/**
 * The screens Material still showed in Galaxy's look (Rubén, 10-nov, 17:49: «sí, también, y hazlo
 * con lógica»): Actualizaciones, a song's page, Identificar and a section of Biblioteca fixed in the
 * bar, in style Material.
 */
class MaterialScreensShots : MaterialShots() {
    private fun show(content: @Composable (AppNavigator) -> Unit) = setMaterial(0xFF3D7F7E.toInt()) {
        val nav = rememberNavController()
        val navigator = remember(nav) { AppNavigator(nav) {} }
        CompositionLocalProvider(LocalNavigator provides navigator) { content(navigator) }
    }

    private fun settle() { repeat(20) { compose.mainClock.advanceTimeBy(100); Thread.sleep(10) }; compose.waitForIdle() }

    @Test fun updates() {
        show { MaterialUpdatesScreen(PaddingValues()) }
        settle()
        compose.waitUntil(10_000) { runCatching { compose.onNodeWithText("Historial de versiones").assertExists() }.isSuccess }
        compose.onNodeWithText("Actualizaciones").assertExists()
        settle()
        // The newest open, with its changes (opened once the history has loaded: waited for, in a loaded machine it took longer).
        // Any of its blocks: a version may have only fixes (3.1.9), with no «Novedades».
        compose.waitUntil(10_000) {
            listOf("Novedades", "Cambios", "Arreglos").any { runCatching { compose.onNodeWithText(it).assertExists() }.isSuccess }
        }
        if (System.getProperty("shots") != null) shot("m_updates")
    }

    @Test fun section() {
        show { MaterialLibraryScreen(PaddingValues(), it, only = LibraryTab.ALBUMS) }
        settle()
        // Its own title, not «Biblioteca», and no tabs.
        compose.onNodeWithText("Álbumes").assertExists()
        if (System.getProperty("shots") != null) shot("m_section")
    }

    @Test fun identify() {
        show { com.rubengb.kalena.ui.identify.IdentifyScreen(PaddingValues()) }
        settle()
        compose.onNodeWithText("Identificar canción").assertExists()
        if (System.getProperty("shots") != null) shot("m_identify")
    }

    @Test fun song() {
        val s = song("Shameless", "Camila Cabello").copy(artwork = art("al-romance", 20f), album = "Romance", playCount = 12, trackGainDb = -7.4f)
        val file = com.rubengb.kalena.domain.model.FileAudioInfo("flac", "flac", null, 1_411_000, 24, 96_000, 2, "stereo", com.rubengb.kalena.domain.model.SpatialFormat.NONE, 48_000_000)
        fakeServerCovers()
        show { MaterialSongScreen(s.id, PaddingValues(), shown = com.rubengb.kalena.data.repository.SongDetail(s, file, null, null)) }
        settle()
        compose.onNodeWithText("Canción").assertExists()
        compose.onNodeWithText("Archivo").assertExists()
        compose.onNodeWithText("Detalles").assertExists()
        if (System.getProperty("shots") != null) shot("m_song")
    }
}
