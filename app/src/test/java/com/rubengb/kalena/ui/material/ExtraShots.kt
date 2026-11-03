package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Shuffle and repeat turning on, frame by frame. */
class ExtraShots : MaterialShots() {
    @Test fun toggles() {
        assumeTrue(System.getProperty("shots") != null)
        var on by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) {
            Row {
                ExtraButton("shuffle", "Aleatorio", on, ExtraMotion.SHUFFLE) {}
                ExtraButton(if (on) "repeat_one" else "repeat", "Repetir", on, ExtraMotion.REPEAT) {}
            }
        }
        compose.mainClock.advanceTimeBy(200)
        compose.runOnIdle { on = true }
        for (i in 0..10) { compose.mainClock.advanceTimeBy(50); shot("extra_%02d".format(i)) }
    }
}
