package com.rubengb.kalena.ui.material

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** 3.8.5: Material's equalizer with Material 3 Expressive's vertical sliders (the bands, custom levels). */
open class EqualizerShots : MaterialShots() {
    @Test fun bands() {
        assumeTrue(System.getProperty("shots") != null)
        compose.mainClock.autoAdvance = false
        val caps = com.rubengb.kalena.player.audio.EqualizerCapabilities(listOf(60_000, 230_000, 910_000, 3_600_000, 14_000_000), -1500, 1500, listOf("Normal", "Rock", "Pop"))
        setMaterial(0xFF3D7F7E.toInt()) {
            var s by remember { mutableStateOf(com.rubengb.kalena.data.settings.AppSettings(eqEnabled = true, eqPreset = -1, eqBandLevels = listOf(600, 300, -200, 450, 900))) }
            MaterialEqualizer(caps, s, androidx.compose.foundation.layout.PaddingValues(), onBack = {}) { f -> s = f(s) }
        }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        shot("equalizer")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class EqualizerShotsTablet : EqualizerShots() { override val tablet = true }
