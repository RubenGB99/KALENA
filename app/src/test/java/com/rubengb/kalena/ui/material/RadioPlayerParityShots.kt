package com.rubengb.kalena.ui.material

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.player.LocalPlayerMorph
import com.rubengb.kalena.ui.player.PlayerMorph
import org.junit.Assert.assertEquals
import org.junit.Test

/** 3.3.0: Material's radio player on a tablet with Galaxy's row of stations (none on the phone). */
open class RadioPlayerParityShots : MaterialShots() {
    @Test fun stationStrip() {
        val stations = container.radio.kalena.value.take(5)
        stations.forEach { container.radio.add(it) }
        playing(com.rubengb.kalena.data.radio.Radio.song(stations[1]))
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
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        val ringed = compose.onAllNodesWithContentDescription(stations[1].shownName + ", sonando").fetchSemanticsNodes().size
        assertEquals(if (tablet) 1 else 0, ringed)
        if (System.getProperty("shots") != null) shot("radio_emisoras")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class RadioPlayerParityTabletShots : RadioPlayerParityShots() {
    override val tablet = true
}

@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class RadioPlayerParityTabletPortraitShots : RadioPlayerParityShots() {
    override val tablet = true
}
