package com.rubengb.kalena.ui.material

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Ajustes in style Material (the categories and one of them). */
class SettingsShots : MaterialShots() {
    private fun render(name: String, category: String?) {
        assumeTrue(System.getProperty("shots") != null)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3D7F7E.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { com.rubengb.kalena.ui.settings.SettingsScreen(androidx.compose.foundation.layout.PaddingValues(), category) }
        }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        shot(name)
    }

    @Test fun list() = render("settings", null)

    @Test fun appearance() = render("settings_appearance", "APPEARANCE")
}
