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

/** The full player changing song (next), frame by frame: cover, texts and colours. */
class ChangeShots : MaterialShots() {
    @Test fun next() {
        assumeTrue(System.getProperty("shots") != null)
        val songs = listOf(song("SUPERESTRELLA", "Aitana"), song("Believer", "Imagine Dragons"), song("Shameless", "Camila Cabello"))
        queue(songs, 0, isPlaying = false)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            val morph = remember { PlayerMorph() }
            LaunchedEffect(Unit) { morph.progress.snapTo(1f) }
            CompositionLocalProvider(LocalNavigator provides navigator, LocalPlayerMorph provides morph) { FullPlayer(onCollapse = {}) }
        }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        shot("change_00")
        compose.runOnIdle { queue(songs, 1, isPlaying = false) }
        for (i in 1..36) {
            compose.mainClock.advanceTimeBy(16)
            if (i % 3 == 0) shot("change_%02d".format(i))
        }
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        shot("change_99")
    }
}
