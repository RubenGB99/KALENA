package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Test

/** «Sin conexión» in style Material (Rubén, 10-nov, 17:40), with no explanation under its title. */
open class OfflineShots : MaterialShots() {
    @Test fun offlineScreen() {
        setMaterial(0xFF8D6E3F.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { MaterialOfflineScreen(PaddingValues()) }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Sin conexión").assertExists()
        compose.onNodeWithText("Reintentar").assertExists()
        compose.onNodeWithText("Nada descargado todavía").assertExists()
        // Rubén: «quita la explicación… lo de No se puede conectar con Jellyfin».
        compose.onAllNodesWithText("No se puede conectar", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("no tiene conexión", substring = true).assertCountEquals(0)
        if (System.getProperty("shots") != null) shot("offline_material")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class OfflineShotsTablet : OfflineShots() {
    override val tablet = true
}
