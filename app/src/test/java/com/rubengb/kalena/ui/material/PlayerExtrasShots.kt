package com.rubengb.kalena.ui.material

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.player.LocalPlayerMorph
import com.rubengb.kalena.ui.player.PlayerMorph
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The player's row of buttons (aleatorio, Kalena Connect, cola, repetir), Rubén, 16-dic: «¿cómo
 * quedarían cada una de esas 2 opciones?»: joined (A) and in a floating toolbar (B), shuffle on and
 * «repetir una» on, the phone and the tablet.
 */
open class PlayerExtrasShots : MaterialShots() {
    private fun render(name: String, floating: Boolean) {
        assumeTrue(System.getProperty("shots") != null)
        PlayerExtrasLook.floating = floating
        val f = com.rubengb.kalena.player.PlayerConnection::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val flow = f.get(container.player) as kotlinx.coroutines.flow.MutableStateFlow<com.rubengb.kalena.player.PlayerUiState>
        val s = song("SUPERESTRELLA", "Aitana")
        flow.value = com.rubengb.kalena.player.PlayerUiState(connected = true, current = s, currentIndex = 0, isPlaying = false, playWhenReady = false, durationMs = 200_000, hasNext = true, hasPrevious = true, shuffle = true, repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            val morph = remember { PlayerMorph() }
            LaunchedEffect(Unit) { morph.progress.snapTo(1f) }
            CompositionLocalProvider(LocalNavigator provides navigator, LocalPlayerMorph provides morph) {
                MaterialPlayerScreen(onCollapse = {}, hideArt = { false }, onArt = {})
            }
        }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        shot(name + if (tablet) "_tab" else "")
        PlayerExtrasLook.floating = false
    }

    @Test fun joined() = render("botones_a_unidos", false)
    @Test fun floating() = render("botones_b_flotante", true)
}

class PlayerExtrasTabletShots : PlayerExtrasShots() { override val tablet = true }
