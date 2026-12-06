package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.settings.SettingsScreen
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 3.6.20, for Jorge (it changes Galaxy's look): the search of «Ajustes» in both styles — the
 * results while writing, and a section opened from one of them with the option lit up.
 */
open class SettingsSearchShots : MaterialShots() {
    private fun show(galaxy: Boolean, name: String, write: String? = null, advanceMs: Long = 3000, content: @Composable () -> Unit) {
        assumeTrue(System.getProperty("shots") != null)
        // (A text field's cursor never lets Compose go idle.)
        compose.mainClock.autoAdvance = false
        val body: @Composable () -> Unit = {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { content() }
        }
        if (galaxy) setGalaxy(body) else setMaterial(0xFFB4635A.toInt(), body)
        repeat(10) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        if (write != null) compose.onNode(hasSetTextAction()).performTextInput(write)
        var left = advanceMs
        while (left > 0) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); left -= 100 }
        shot(name)
    }

    @Test fun galaxyEmpty() = show(true, "ajustes_buscar_galaxy") { SettingsScreen(PaddingValues()) }
    @Test fun galaxyResults() = show(true, "ajustes_buscar_galaxy_letras", write = "letras") { SettingsScreen(PaddingValues()) }
    @Test fun galaxyNothing() = show(true, "ajustes_buscar_galaxy_nada", write = "zzz") { SettingsScreen(PaddingValues()) }
    // The light at its brightest (it holds from 0.54 to 1.24 s after the section opens; the shot is
    // at about 1.1 s) and the option scrolled into view.
    @Test fun galaxyLit() = show(true, "ajustes_buscar_galaxy_opcion", advanceMs = 100) { SettingsScreen(PaddingValues(), "LYRICS", focus = "Desplazamiento suave") }

    @Test fun materialEmpty() = show(false, "ajustes_buscar_material") { SettingsScreen(PaddingValues()) }
    @Test fun materialResults() = show(false, "ajustes_buscar_material_letras", write = "letras") { SettingsScreen(PaddingValues()) }
    @Test fun materialLit() = show(false, "ajustes_buscar_material_opcion", advanceMs = 100) { SettingsScreen(PaddingValues(), "CACHE", focus = "Borrar letras guardadas") }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class SettingsSearchTabletShots : SettingsSearchShots() {
    override val tablet = true
}
