package com.rubengb.kalena.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.player.PlayerMorph
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.roundToInt

/**
 * Tablet, Inmersivo (reform of 27-oct, §8 «Despliegue continuo»): the tab bar (red) and the
 * mini-player (green) at the bottom while the integrated player (blue, as wide as the panel at that
 * moment) unfolds and folds with the panel's own spring, frame by frame (16 ms), also turned back
 * halfway, to measure that they move as one. Only when KALENA_RENDER is set (pictures in
 * app/build/tablet-unfold, never in the repository).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h800dp-mdpi", application = android.app.Application::class)
class TabletUnfoldRenderTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val out = File("build/tablet-unfold").apply { mkdirs() }
    private var open by mutableStateOf(false)

    private fun frame(name: String) {
        val view = compose.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        File(out, "$name.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun frames(prefix: String, count: Int) {
        for (i in 0 until count) {
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            frame("%s_%03d".format(prefix, i))
        }
    }

    @Test fun unfoldAndFold() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        out.listFiles()?.forEach { it.delete() }
        compose.setContent {
            val panel = remember { Animatable(0f) }
            LaunchedEffect(open) { panel.animateTo(if (open) 1f else 0f, PlayerMorph.Spec) }
            val panelWidthPx = with(LocalDensity.current) { PANEL.toPx() }
            Box(Modifier.fillMaxSize().background(Color.White)) {
                // The integrated player as wide as it is at this moment (from the right edge).
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .fillMaxHeight()
                        .layout { m, c ->
                            val w = (panelWidthPx * panel.value.coerceIn(0f, 1f)).roundToInt()
                            val p = m.measure(c.copy(minWidth = w, maxWidth = w))
                            layout(w, p.height) { p.place(0, 0) }
                        }
                        .background(Color.Blue),
                )
                TabletBottomBar(
                    progress = { panel.value.coerceIn(0f, 1f) },
                    panelWidthPx = panelWidthPx,
                    showOfflineChip = false,
                    bar = { Box(Modifier.fillMaxWidth().height(64.dp).background(Color.Red)) },
                    // As in the app, the mini-player shows only until the panel takes over (a quarter of the way).
                    mini = {
                        Box(
                            Modifier.fillMaxWidth().height(64.dp)
                                .graphicsLayer { alpha = if (panel.value < 0.25f) 1f else 0f }
                                .background(Color.Green),
                        )
                    },
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        frame("start")
        open = true
        frames("open", 40)
        open = false
        frames("close", 40)
        open = true
        frames("half", 8)
        open = false
        frames("back", 40)
    }

    private companion object {
        val PANEL = 384.dp
    }
}
