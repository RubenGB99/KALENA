package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.HomeRoute
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.PlaylistsRoute
import com.rubengb.kalena.ui.navigation.RadioRoute
import com.rubengb.kalena.ui.navigation.TabBarItems
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 3.6.55 (Jorge, 8-dic, «Floating Pill»): the chosen tab's bubble sliding from Inicio to Radio,
 * every 20 ms, in Galaxy's bar and in Material's.
 */
class NavBubbleShots : MaterialShots() {
    private lateinit var navigator: AppNavigator

    private fun bar(galaxy: Boolean, name: String) {
        assumeTrue(System.getProperty("shots") != null)
        compose.mainClock.autoAdvance = false
        val content: @androidx.compose.runtime.Composable () -> Unit = {
            val nav = rememberNavController()
            navigator = remember(nav) { AppNavigator(nav) {} }
            val entry by nav.currentBackStackEntryAsState()
            androidx.compose.runtime.CompositionLocalProvider(LocalNavigator provides navigator) {
                Column {
                    Box(Modifier.fillMaxWidth().height(1.dp)) {
                        NavHost(nav, startDestination = HomeRoute) {
                            composable<HomeRoute> {}
                            composable<PlaylistsRoute> {}
                            composable<RadioRoute> {}
                        }
                    }
                    Row(Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (galaxy) {
                            TabBarItems(entry?.destination, navigator)
                        } else {
                            val bar = com.rubengb.kalena.ui.navigation.rememberBarPages()
                            val tabs = bar.pages.flatten() + bar.profile
                            com.rubengb.kalena.ui.navigation.CiderTabs(
                                tabs,
                                { t -> entry?.destination?.hierarchy?.any { t.matches(it) } == true },
                                navigator,
                                Modifier.fillMaxWidth().height(56.dp),
                            )
                        }
                    }
                }
            }
        }
        if (galaxy) setGalaxy(content) else setMaterial(0xFFE91E63.toInt(), content)
        repeat(10) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot("${name}_00")
        compose.runOnUiThread { navigator.openTab(RadioRoute) }
        for (i in 1..20) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.mainClock.advanceTimeBy(20)
            shot("${name}_%02d".format(i))
        }
    }

    @Test fun galaxy() = bar(galaxy = true, name = "barra_galaxy")
    @Test fun material() = bar(galaxy = false, name = "barra_material")
}
