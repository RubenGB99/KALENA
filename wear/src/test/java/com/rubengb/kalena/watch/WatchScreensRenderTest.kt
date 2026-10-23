package com.rubengb.kalena.watch

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.wearlink.WearState
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Pictures of Inmersivo's screens on a round 480 px watch (a Galaxy Watch's), to measure them
 * against Rubén's videos of Spotify's watch app with tools/medir_animacion.py (never by eye).
 * The cover comes from outside the repository (WATCH_ART, a picture path); without it, skipped.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w226dp-h226dp-round-watch-340dpi")
class WatchScreensRenderTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val out = File("build/watch-screens").apply { mkdirs() }

    private fun ui(playing: Boolean): WatchUi {
        val path = System.getenv("WATCH_ART")
        assumeTrue("WATCH_ART not given", path != null && File(path).exists())
        val art = BitmapFactory.decodeFile(path).asImageBitmap()
        val state = WearState(
            songId = "s1", title = System.getenv("WATCH_TITLE") ?: "Love Is A Long Road", artist = System.getenv("WATCH_ARTIST") ?: "Tom Petty",
            isPlaying = playing, artKey = "k1", positionMs = 70_000, positionAt = System.currentTimeMillis(), durationMs = 240_000,
            artColor = System.getenv("WATCH_COLOR")?.toLong(16)?.toInt(), style = "inmersivo",
        )
        return WatchUi(state = state, stateAt = System.currentTimeMillis(), art = art, artKey = "k1")
    }

    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { WatchTheme { Box(Modifier.fillMaxSize()) { content() } } }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        // Drawn straight from the window (captureToImage waits for a redraw Robolectric never reports).
        val view = compose.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        File(out, "$name.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun controlsPlaying() {
        val u = ui(true)
        shot("controles-sonando") { PlayerControls(u, u.state!!, false, Modifier.fillMaxSize(), {}, {}, {}, {}, {}, {}) }
    }

    @Test fun controlsPaused() {
        val u = ui(false)
        shot("controles-pausa") { PlayerControls(u, u.state!!, false, Modifier.fillMaxSize(), {}, {}, {}, {}, {}, {}) }
    }

    @Test fun coverPaused() {
        val u = ui(false)
        shot("portada-pausa") { PlayerCover(u, u.state!!, false, 226.dp, Modifier.fillMaxSize()) {} }
    }

    @Test fun coverPlaying() {
        val u = ui(true)
        shot("portada-sonando") { PlayerCover(u, u.state!!, false, 226.dp, Modifier.fillMaxSize()) {} }
    }
}

/** Every icon of the controls' bottom row, big, to check each is drawn whole (Rubén, 24-oct). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w226dp-h226dp-round-watch-340dpi")
class WatchIconsRenderTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun icons() {
        compose.setContent {
            WatchTheme {
                androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().androidBackground()) {
                    val u = 0.55.dp
                    androidx.compose.foundation.layout.Row {
                        listOf(Output.PHONE, Output.WATCH, Output.HEADPHONES, Output.SPEAKER).forEach { OutputGlyph(it, 2, u) }
                    }
                    androidx.compose.foundation.layout.Row {
                        listOf(Output.TABLET, Output.TV, Output.COMPUTER, Output.OTHER).forEach { OutputGlyph(it, 1, u) }
                    }
                    androidx.compose.foundation.layout.Row {
                        OutputGlyph(Output.PHONE, 0, u)
                        SaveGlyph(false, androidx.compose.ui.graphics.Color.White, u)
                        SaveGlyph(true, androidx.compose.ui.graphics.Color(0xFF4FC3F7), u)
                        QueueGlyph(u * 1.6f)
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        File(File("build/watch-screens").apply { mkdirs() }, "iconos.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}

private fun Modifier.androidBackground() = this.background(androidx.compose.ui.graphics.Color(0xFF333333))
