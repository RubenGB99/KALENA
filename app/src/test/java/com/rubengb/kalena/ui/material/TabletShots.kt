package com.rubengb.kalena.ui.material

import com.rubengb.kalena.data.settings.ScreenMode
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.MainScaffold
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assume.assumeTrue
import org.junit.Test
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import org.robolectric.annotation.Config

/** The whole app on a tablet (landscape), style Material: bar, mini-player and the side panel. */
@Config(qualifiers = "w1280dp-h800dp-land-mdpi")
class TabletShots : MaterialShots() {
    @Test fun tablet() {
        assumeTrue(System.getProperty("shots") != null)
        playing(song("SUPERESTRELLA", "Aitana"), isPlaying = false)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) { MainScaffold(LayoutClass.EXPANDED, open, ScreenMode.TABLET) }
        repeat(30) { compose.mainClock.advanceTimeBy(100) }
        shot("tablet_home")
        compose.runOnIdle { open.value = 1 }
        for (i in 1..8) { compose.mainClock.advanceTimeBy(50); shot("tablet_open_%02d".format(i)) }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        shot("tablet_panel")
        compose.onNodeWithContentDescription("Pantalla completa").performClick()
        for (i in 1..6) { compose.mainClock.advanceTimeBy(60); shot("tablet_full_%02d".format(i)) }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        shot("tablet_full")
    }
}
