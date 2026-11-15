package com.rubengb.kalena.ui.material

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.player.FullPlayer
import com.rubengb.kalena.ui.player.LocalPlayerMorph
import com.rubengb.kalena.ui.player.PlayerMorph
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The full player of style Material, open. */
open class PlayerShots : MaterialShots() {
    private fun render(name: String, isPlaying: Boolean, screen: Boolean = true) {
        assumeTrue(System.getProperty("shots") != null)
        if (vivid || System.getProperty("photo") != null) vividSong() else playing(song("SUPERESTRELLA", "Aitana"), isPlaying = isPlaying)
        // The wave and the karaoke never stop while playing: the clock is moved by hand.
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            val morph = remember { PlayerMorph() }
            LaunchedEffect(Unit) { morph.progress.snapTo(1f) }
            CompositionLocalProvider(LocalNavigator provides navigator, LocalPlayerMorph provides morph) {
                if (screen) MaterialPlayerScreen(onCollapse = {}, hideArt = { false }, onArt = {}) else FullPlayer(onCollapse = {})
            }
        }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        shot(name)
    }

    @Test fun playing() = render("player_playing", true)

    @Test fun paused() = render("player_paused", false)

    @Test fun queue() {
        assumeTrue(System.getProperty("shots") != null)
        queue(listOf(song("SUPERESTRELLA", "Aitana"), song("Believer", "Imagine Dragons"), song("Shameless", "Camila Cabello")), 0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) { MaterialQueueSheet(com.rubengb.kalena.ui.navigation.LocalAppContainer.current.player.state.value, onDismiss = {}) }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        shot("player_queue")
    }
}

class PlayerShotsFormas : PlayerShots() {
    override val look = com.rubengb.kalena.data.settings.MaterialLook.SHAPES
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class PlayerShotsFormasTablet : PlayerShots() {
    override val tablet = true
    override val look = com.rubengb.kalena.data.settings.MaterialLook.SHAPES
}

class PlayerShotsTonal : PlayerShots() {
    override val look = com.rubengb.kalena.data.settings.MaterialLook.TONAL
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class PlayerShotsTonalTablet : PlayerShots() {
    override val tablet = true
    override val look = com.rubengb.kalena.data.settings.MaterialLook.TONAL
}

class PlayerShotsEditorial : PlayerShots() {
    override val look = com.rubengb.kalena.data.settings.MaterialLook.EDITORIAL
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class PlayerShotsEditorialTablet : PlayerShots() {
    override val tablet = true
    override val look = com.rubengb.kalena.data.settings.MaterialLook.EDITORIAL
}
