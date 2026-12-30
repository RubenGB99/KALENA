package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.data.settings.ScreenMode
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.CollapsingTabBar
import com.rubengb.kalena.ui.navigation.HomeRoute
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.MainScaffold
import com.rubengb.kalena.ui.navigation.TabBarCollapse
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Galaxy's bar and mini-player folding, step by step, on a phone (its tests were only Material's old bar's). */
class GalaxyBarShots : MaterialShots() {
    private fun fold(withMini: Boolean, name: String) {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        if (withMini) playing(song("Eyes Closed", "Imagine Dragons").copy(artwork = art("gbar", 20f)), isPlaying = false)
        compose.mainClock.autoAdvance = false
        var bar: TabBarCollapse? = null
        setGalaxy {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            val scope = rememberCoroutineScope()
            val c = remember { TabBarCollapse(scope) }
            bar = c
            CompositionLocalProvider(LocalNavigator provides navigator) {
                Box(Modifier.fillMaxSize()) {
                    NavHost(nav, startDestination = HomeRoute) { composable<HomeRoute> {} }
                    val entry by nav.currentBackStackEntryAsState()
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp)) { CollapsingTabBar(c, withMini, entry?.destination, navigator, onExpandPlayer = {}) }
                }
            }
        }
        settle()
        for (i in 0..5) {
            compose.runOnIdle { bar!!.progress.floatValue = i / 5f }
            repeat(4) { compose.mainClock.advanceTimeBy(100) }
            shot("${name}_$i")
        }
    }

    private fun settle(n: Int = 20) = repeat(n) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }

    @Test fun alone() = fold(false, "gbarra_sola")
    @Test fun withMini() = fold(true, "gbarra_mini")
}

/** Galaxy's tablet: its bar, its mini-player and the player's panel opening on the right. */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class GalaxyBarTabletShots : MaterialShots() {
    override val tablet = true

    @Test fun panel() {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        playing(song("Eyes Closed", "Imagine Dragons").copy(artwork = art("gbar", 20f)), isPlaying = false)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        setGalaxy { MainScaffold(LayoutClass.EXPANDED, open, ScreenMode.TABLET) }
        repeat(30) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot("gtablet_0")
        compose.runOnIdle { open.value = 1 }
        repeat(6) { compose.mainClock.advanceTimeBy(80); shot("gtablet_abre_$it") }
        repeat(20) { Thread.sleep(30); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot("gtablet_abierto")
    }
}
