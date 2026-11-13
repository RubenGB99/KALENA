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
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.HomeRoute
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.SearchRoute
import com.rubengb.kalena.ui.navigation.MaterialNavFold
import com.rubengb.kalena.ui.navigation.MaterialBottomArea
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The floating bar folding, frame by frame (0 = whole bar … 1 = folded row), on Inicio. */
class BarShots : MaterialShots() {
    @Test fun folding() = fold(withMini = false, prefix = "bar_fold")

    @Test fun foldingWithMini() = fold(withMini = true, prefix = "mini_fold")

    private fun fold(withMini: Boolean, prefix: String) {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        if (withMini) playing(song("SUPERESTRELLA", "Aitana").copy(artwork = art("sup", 220f)))
        // (The mini's bars move for as long as something plays: with the clock running by itself
        // Compose is never idle; it was failing on main too, 13-nov.)
        if (withMini) compose.mainClock.autoAdvance = false
        var collapse: MaterialNavFold? = null
        setMaterial(0xFF3D7F7E.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            val scope = rememberCoroutineScope()
            val c = remember { MaterialNavFold(scope) }
            collapse = c
            CompositionLocalProvider(LocalNavigator provides navigator) {
                Box(Modifier.fillMaxSize()) {
                    NavHost(nav, startDestination = HomeRoute) {
                        composable<HomeRoute> {}
                        composable<SearchRoute> {}
                    }
                    val entry by nav.currentBackStackEntryAsState()
                    Box(Modifier.align(Alignment.BottomCenter)) {
                        MaterialBottomArea(c, showMini = withMini, destination = entry?.destination, navigator = navigator, onExpandPlayer = {}, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        compose.waitForIdle()
        repeat(10) { Thread.sleep(100); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
        for (i in 0..10) {
            compose.runOnIdle { kotlinx.coroutines.runBlocking { collapse!!.progress.snapTo(i / 10f) } }
            compose.waitForIdle()
            shot("${prefix}_%02d".format(i))
        }
    }
}
