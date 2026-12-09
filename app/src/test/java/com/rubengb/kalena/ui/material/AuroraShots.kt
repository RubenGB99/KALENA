package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.rubengb.kalena.ui.identify.GalaxyIdentifyGlows
import com.rubengb.kalena.ui.identify.GlowMood
import com.rubengb.kalena.ui.theme.GalaxyBackdrop
import com.rubengb.kalena.ui.theme.GalaxyLayout
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 3.6.55 (Jorge, 8-dic: the player's aurora «a trompicones», Identificar's «muy simple»): both
 * glows for 6 s at 5 frames a second (a video is put together from them), with Housewife's reds.
 */
class AuroraShots : MaterialShots() {
    private val reds = listOf(Color(0xFFB3122E), Color(0xFF7A1020), Color(0xFFE0603A))

    private fun film(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        assumeTrue(System.getProperty("shots") != null)
        compose.mainClock.autoAdvance = false
        setGalaxy(content)
        compose.mainClock.advanceTimeBy(1_500)
        for (i in 0 until 30) {
            compose.mainClock.advanceTimeBy(200)
            shot("${name}_%02d".format(i))
        }
    }

    @Test fun player() = film("aurora_reproductor") {
        GalaxyBackdrop(reds, GalaxyLayout.PHONE, motion = true, modifier = Modifier.fillMaxSize())
    }

    @Test fun identifyAtRest() = film("aurora_identificar_reposo") {
        Box(Modifier.fillMaxSize()) {
            GalaxyIdentifyGlows(GlowMood.REST, 0f, null, centre = { Offset(540f, 760f) }, radius = { 340f }, reduceMotion = false, modifier = Modifier.fillMaxSize())
        }
    }

    @Test fun identifyListening() = film("aurora_identificar_escuchando") {
        Box(Modifier.fillMaxSize()) {
            GalaxyIdentifyGlows(GlowMood.LISTENING, 0.5f, null, centre = { Offset(540f, 760f) }, radius = { 340f }, reduceMotion = false, modifier = Modifier.fillMaxSize())
        }
    }
}
