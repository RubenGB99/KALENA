package com.rubengb.kalena.ui.material

import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.rubengb.kalena.data.settings.ScreenMode
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.MainScaffold
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The back gesture in Material, frame by frame as the finger moves (predictive back). */
class BackShots : MaterialShots() {
    @Test fun gesture() {
        assumeTrue(System.getProperty("shots") != null)
        playing(song("SUPERESTRELLA", "Aitana"), isPlaying = false)
        var dispatcher: OnBackPressedDispatcher? = null
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) {
            dispatcher = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            MainScaffold(LayoutClass.COMPACT, MutableStateFlow(0), ScreenMode.MOBILE)
        }
        repeat(30) { compose.mainClock.advanceTimeBy(100) }
        compose.onAllNodesWithContentDescription("Perfil")[0].performClick()  // the bar's profile is a picture with a description, no text
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        compose.onNodeWithText("Ajustes").performClick()
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        shot("back_00")
        compose.runOnIdle { dispatcher!!.dispatchOnBackStarted(BackEventCompat(10f, 1000f, 0f, BackEventCompat.EDGE_LEFT)) }
        for (p in listOf(0.2f, 0.4f, 0.6f, 0.8f)) {
            compose.runOnIdle { dispatcher!!.dispatchOnBackProgressed(BackEventCompat(10f + 900f * p, 1000f, p, BackEventCompat.EDGE_LEFT)) }
            repeat(3) { compose.mainClock.advanceTimeBy(16) }
            shot("back_%02d".format((p * 10).toInt()))
        }
        compose.runOnIdle { dispatcher!!.onBackPressed() }
        for (i in 1..4) { compose.mainClock.advanceTimeBy(60); shot("back_done_$i") }
    }
}
