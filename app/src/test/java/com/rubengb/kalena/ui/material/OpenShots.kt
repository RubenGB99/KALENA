package com.rubengb.kalena.ui.material

import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.MainScaffold
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The whole app (MainScaffold) with a song: the player opening from the mini-player and closing, frame by frame. */
class OpenShots : MaterialShots() {
    @Test fun openAndClose() {
        assumeTrue(System.getProperty("shots") != null)
        playing(song("SUPERESTRELLA", "Aitana"), isPlaying = false)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        var back: androidx.activity.OnBackPressedDispatcher? = null
        setMaterial(0xFFE91E63.toInt()) {
            back = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            MainScaffold(LayoutClass.COMPACT, open)
        }
        repeat(30) { compose.mainClock.advanceTimeBy(100) }
        shot("open_00_rest")
        compose.runOnIdle { open.value = 1 }
        for (i in 1..40) {
            compose.mainClock.advanceTimeBy(16)
            if (i % 2 == 0) shot("open_%02d".format(i))
        }
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        shot("open_99_open")
        // Closing with «atrás», frame by frame.
        compose.runOnUiThread { back!!.onBackPressed() }
        for (i in 1..40) {
            compose.mainClock.advanceTimeBy(16)
            if (i % 2 == 0) shot("close_%02d".format(i))
        }
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        shot("close_99_closed")
    }
}
