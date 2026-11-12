package com.rubengb.kalena.ui.material

import android.view.View
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.HomeRoute
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rubén, 12-nov, 13:00 (video): in Biblioteca the tabs (Playlists, Artistas, Álbumes, Canciones)
 * went up to the very top while scrolling, under the clock, the battery and the Wi-Fi. With a
 * phone's status bar (the insets the system gives), they stop right below it.
 */
class LibraryTabsUnderStatusBarShots : MaterialShots() {
    @Test fun theTabsStopBelowTheStatusBar() {
        var view: View? = null
        setMaterial(0xFFE91E63.toInt()) {
            view = LocalView.current
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) {
                NavHost(nav, startDestination = HomeRoute) {
                    composable<HomeRoute> { MaterialLibraryScreen(PaddingValues(bottom = 2400.dp), navigator) }
                }
            }
        }
        compose.waitForIdle()
        // The status bar of a phone: 40 dp.
        val density = compose.onRoot().fetchSemanticsNode().layoutInfo.density.density
        val bar = (40 * density).toInt()
        compose.runOnUiThread {
            ViewCompat.dispatchApplyWindowInsets(
                view!!,
                WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, bar, 0, 0))
                    .setVisible(WindowInsetsCompat.Type.statusBars(), true).build(),
            )
        }
        repeat(10) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
        val title = compose.onNodeWithText("Biblioteca").getBoundsInRoot()
        assertTrue("the title below the bar: ${title.top}", title.top.value * density >= bar)
        shot("library_statusbar_top")
        repeat(3) { compose.onRoot().performTouchInput { swipeUp() }; compose.mainClock.advanceTimeBy(1000); compose.waitForIdle() }
        val tabs = compose.onNodeWithText("Artistas").getBoundsInRoot()
        shot("library_statusbar_scrolled")
        // Scrolled: the title is gone and the tabs are stuck at the top, below the bar.
        assertTrue("scrolled: the title went up", compose.onAllNodesWithTextCount("Biblioteca") == 0 || compose.onNodeWithText("Biblioteca").getBoundsInRoot().bottom.value * density <= bar)
        assertTrue("the tabs below the bar: ${tabs.top} dp, bar 40 dp", tabs.top.value * density >= bar)
        assertTrue("the tabs right below the bar, not lower: ${tabs.top} dp", tabs.top.value < 40 + 40)
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().size
}
