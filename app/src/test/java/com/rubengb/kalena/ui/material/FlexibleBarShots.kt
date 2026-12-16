package com.rubengb.kalena.ui.material

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Material 3 Expressive's flexible top bar in Ajustes (Rubén, 16-dic: «cambia lo que queda y me
 * muestras imágenes»): a page at the top (the title big) and gone up (the title in the bar).
 */
open class FlexibleBarShots : MaterialShots() {
    @Test fun appearanceScrolled() {
        assumeTrue(System.getProperty("shots") != null)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3D7F7E.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { com.rubengb.kalena.ui.settings.SettingsScreen(androidx.compose.foundation.layout.PaddingValues(), "APPEARANCE") }
        }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        shot("barra_titulo_arriba")
        compose.onRoot().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = bottom * 0.3f, durationMillis = 400) }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        shot("barra_titulo_abajo")
    }
}

class FlexibleBarTabletShots : FlexibleBarShots() { override val tablet = true }
