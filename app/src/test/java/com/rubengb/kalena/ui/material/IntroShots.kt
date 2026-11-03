package com.rubengb.kalena.ui.material

import com.rubengb.kalena.ui.components.StartIntroState
import org.junit.Assume.assumeTrue
import org.junit.Test
import androidx.compose.foundation.layout.fillMaxSize

/** Material's opening, frame by frame (the prototype's `intro()`). */
class IntroShots : MaterialShots() {
    @Test fun frames() {
        assumeTrue(System.getProperty("shots") != null)
        StartIntroState.done = false
        StartIntroState.markReady()
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSizeCompat()) {
                MaterialStartIntro(reduceMotion = false)
            }
        }
        var t = 0
        for (at in listOf(0, 80, 160, 240, 400, 700, 1000, 1100, 1200, 1300, 1450, 1700, 2200)) {
            compose.mainClock.advanceTimeBy((at - t).toLong().coerceAtLeast(16)); t = at
            shot("intro_%04d".format(at))
        }
        StartIntroState.done = true
    }
}

private fun androidx.compose.ui.Modifier.fillMaxSizeCompat() = this.then(androidx.compose.ui.Modifier.fillMaxSize())
