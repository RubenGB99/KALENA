package com.rubengb.kalena.ui.edit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Rubén, 17-dic («echa un vistazo por si nos dejamos algo»): the windows left, before and after. */
open class LeftoverWindowsShots : com.rubengb.kalena.ui.material.MaterialShots() {
    internal fun show(name: String, then: () -> Unit = {}, content: @Composable () -> Unit) {
        assumeTrue(System.getProperty("shots") != null)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFB4635A.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { content() }
        }
        repeat(8) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        then()
        repeat(12) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot("left_$name")
    }

    @Test fun font() = show("font", then = { compose.onNodeWithText("Tipografía").performClick() }) {
        com.rubengb.kalena.ui.settings.FontSetting(com.rubengb.kalena.data.settings.AppSettings(), material = true) {}
    }
    @Test fun changes() = show("changes") {
        ConfirmChanges(listOf("Título: «LA GRACIOSA» → «La Graciosa»", "Artistas: Quevedo; Elvis Crespo", "Año: 2026"), {}, {})
    }
    @Test fun newPlaylist() = show("new_playlist") { com.rubengb.kalena.ui.components.CreatePlaylistDialog({}, {}, initial = "Verano 2026") }

    // New in 3.8.0 (no «before»: they had no function of their own).
    @Test fun leave() = show("leave") { LeaveWithoutSaving("Los cambios que has hecho no se guardarán.", {}, {}) }
    @Test fun swatch() = show("swatch") { com.rubengb.kalena.ui.settings.SwatchDialog({}, {}) }
}

/** 3.8.0: the same windows on a tablet held sideways. */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class LeftoverWindowsShotsTablet : LeftoverWindowsShots() {
    override val tablet = true
}
