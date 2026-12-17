package com.rubengb.kalena.ui.material

import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Rubén, 17-dic («¿por qué Material siempre está en color cian?» → «colores de la canción que
 * suena»): Inicio and Ajustes with Kalena's fixed colour and with the colours of real covers playing
 * (-Dportadas or env PORTADAS: a folder of covers, never in the repository).
 */
class ColourScreensShots : MaterialShots() {
    private fun seedOf(name: String): Int {
        if (name == "cian") return 0xFF3D7F7E.toInt()
        // Rubén, 17-dic: «el cian no puede ser el color cuando no suena nada, quiero que sea verde oscurillo».
        when (name) { "bosque" -> return 0xFF2F6B3F.toInt(); "musgo" -> return com.rubengb.kalena.ui.MATERIAL_IDLE_SEED; "esmeralda" -> return 0xFF1E5C45.toInt() }
        val dir = (System.getProperty("portadas") ?: System.getenv("PORTADAS"))?.let(::File)
        assumeTrue(dir != null && File(dir, "$name.png").isFile && System.getProperty("shots") != null)
        return com.rubengb.kalena.ui.theme.toneOf(BitmapFactory.decodeFile(File(dir, "$name.png").path))!!
    }

    private fun settings(name: String) {
        val seed = seedOf(name)
        compose.mainClock.autoAdvance = false
        setMaterial(seed, seed) {
            val nav = androidx.navigation.compose.rememberNavController()
            val navigator = androidx.compose.runtime.remember(nav) { com.rubengb.kalena.ui.navigation.AppNavigator(nav) {} }
            androidx.compose.runtime.CompositionLocalProvider(LocalNavigator provides navigator) {
                com.rubengb.kalena.ui.settings.SettingsScreen(PaddingValues(), null)
            }
        }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        shot("color_ajustes_$name")
    }

    @Test fun cian() = settings("cian")
    @Test fun bosque() = settings("bosque")
    @Test fun musgo() = settings("musgo")
    @Test fun esmeralda() = settings("esmeralda")
    @Test fun futurenostalgia() = settings("futurenostalgia")
    @Test fun lafalda() = settings("lafalda")
    @Test fun tpwk() = settings("tpwk")
}
