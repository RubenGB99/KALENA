package com.rubengb.kalena.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.ui.theme.ImmersiveShapes
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Inmersivo's bar, controls and bottom row drawn on a 393 dp wide phone (Apple's screenshots are of
 * a 393 pt iPhone), to measure them against Apple's with numbers. Only when KALENA_RENDER is set
 * (it takes a while; the pictures go to app/build/immersive-render and never into the repository).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class ImmersiveRenderTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val out = File("build/immersive-render").apply { mkdirs() }

    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        compose.setContent { Box(Modifier.fillMaxSize().background(Color(0xFF2C3E50))) { content() } }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        File(out, "$name.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Composable
    private fun Player(playing: Boolean, queueOpen: Boolean, name: String?) {
        Column(Modifier.fillMaxWidth().padding(horizontal = ImmersiveShapes.SIDE_MARGIN).padding(top = 100.dp)) {
            SeekBar(positionMs = 81_000, durationMs = 207_000, onSeek = {}, immersive = true, timesMinHeight = 24.dp)
            Spacer(Modifier.height(30.dp))
            ImmersiveTransport(
                state = PlayerUiState(isPlaying = playing, hasNext = true),
                onPrevious = {}, onPlayPause = {}, onNext = {},
            )
            Spacer(Modifier.height(60.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = CentredArrangement(floatArrayOf(-ImmersiveShapes.ROW_OFFSET, 0f, ImmersiveShapes.ROW_OFFSET)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OnToggle(false, "", "", {}) { tint -> Icon(Icons.Rounded.Lyrics, null, tint = tint, modifier = Modifier.size(ImmersiveShapes.ROW_ICON)) }
                OutputButton(Icons.Rounded.Headphones, name, name ?: "", Color.White.copy(alpha = ImmersiveShapes.OUTPUT_NAME_ALPHA), Color.White, false) {}
                OnToggle(queueOpen, "", "", {}) { tint -> Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = tint, modifier = Modifier.size(ImmersiveShapes.ROW_ICON)) }
            }
        }
    }

    @Test fun playing() = shot("sonando") { Player(playing = true, queueOpen = true, name = "Danny's AirPods Pro") }

    @Test fun paused() = shot("pausa") { Player(playing = false, queueOpen = false, name = null) }

    /** Play, pause and next at 80 dp tall as drawn in the player, to match Apple's icons by numbers. */
    @Test fun glyphs() = shot("iconos") {
        Row(Modifier.padding(8.dp).height(90.dp)) {
            ApplePlayPauseIcon(isPlaying = false, tint = Color.White, modifier = Modifier.size(80.dp))
            Spacer(Modifier.size(10.dp))
            ApplePlayPauseIcon(isPlaying = true, tint = Color.White, modifier = Modifier.size(80.dp))
            Spacer(Modifier.size(10.dp))
            AppleSkipIcon(next = true, trigger = 0, tint = Color.White, modifier = Modifier.size(width = 80.dp * 68f / 39f, height = 80.dp))
        }
    }
}
