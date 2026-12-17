package com.rubengb.kalena.ui.edit

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.data.library.CollaborationSplitter
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assume.assumeTrue
import org.junit.Test
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.io.File

/**
 * Rubén, 17-dic («añadir a todas esas ventanas las animaciones de botones»): the windows' movement
 * filmed frame by frame (every 16 ms): opening, pressing and letting go. Frames in
 * material-shots/motion_<name>/, put together into a video outside the tests.
 */
class WindowsMotionShots : com.rubengb.kalena.ui.material.MaterialShots() {
    private var frame = 0
    private lateinit var dir: File

    private fun open(name: String, content: @Composable () -> Unit) {
        assumeTrue(System.getProperty("shots") != null)
        dir = File("build/material-shots/motion_$name").apply { deleteRecursively(); mkdirs() }
        frame = 0
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFB4635A.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { content() }
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
    }

    private fun film(ms: Long) {
        repeat((ms / 16).toInt()) {
            compose.mainClock.advanceTimeBy(16)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val bmp: Bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            File(dir, "%04d.png".format(frame++)).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** Holds a finger on [node] for [holdMs] (filmed), then lets go. */
    private fun press(node: androidx.compose.ui.test.SemanticsNodeInteraction, holdMs: Long = 280) {
        node.performTouchInput { down(center) }
        film(holdMs)
        node.performTouchInput { up() }
    }

    @Test fun collaborations() {
        val ready = CollaborationSplitter.State.Ready(
            listOf(
                CollaborationSplitter.Candidate("1", "Quevedo, Elvis Crespo", false),
                CollaborationSplitter.Candidate("2", "Tyler, The Creator", false),
                CollaborationSplitter.Candidate("3", "Bad Bunny & Jhayco", false),
            ),
            listOf(",", "&"), emptyList(),
        )
        open("colaboraciones") { com.rubengb.kalena.ui.settings.CollaborationsDialog(ready, { _, _ -> }, {}) }
        film(700)
        press(compose.onNodeWithText("Tyler, The Creator"))
        film(700)
    }

    @Test fun sync() {
        val track = song("LA GRACIOSA", "Quevedo")
        container.lyricsOffsets.set(track.id, 0L)
        open("sincronizar") { com.rubengb.kalena.ui.player.LyricsSyncSheet(track, onDismiss = {}) }
        film(800)
        press(compose.onNodeWithTag("lyrics_sync_500"))
        film(500)
        press(compose.onNodeWithTag("lyrics_sync_100"), 160)
        film(500)
        press(compose.onNodeWithTag("lyrics_sync_-500"), 160)
        film(700)
    }

    @Test fun sleep() {
        open("temporizador") { com.rubengb.kalena.ui.material.MaterialSleepTimer(on = false, onPick = {}, onDismiss = {}) }
        film(800)
        compose.onNodeWithText("30").performTouchInput { down(center) }
        film(400)
    }

    /** The small round buttons (Material 3 Expressive's icon buttons): pressed and let go; the heart turned on and off. */
    @Test fun iconButtons() {
        open("botones") {
            var fav by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            val scheme = androidx.compose.material3.MaterialTheme.colorScheme
            androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.padding(24.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.testTag("down")) { com.rubengb.kalena.ui.material.IconButton48("keyboard_arrow_down", "Cerrar") {} }
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.testTag("full")) { com.rubengb.kalena.ui.material.IconButton48("open_in_full", "Pantalla completa") {} }
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.testTag("more")) { com.rubengb.kalena.ui.material.IconButton48("more_vert", "Más") {} }
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.testTag("fav")) {
                    com.rubengb.kalena.ui.material.IconButton48("favorite", "Me gusta", fill = fav, checked = fav, tint = if (fav) scheme.primary else scheme.onSurfaceVariant) { fav = !fav }
                }
            }
        }
        film(200)
        press(compose.onNodeWithTag("down"), 300); film(300)
        press(compose.onNodeWithTag("more"), 300); film(300)
        press(compose.onNodeWithTag("fav"), 220); film(600)
        press(compose.onNodeWithTag("fav"), 220); film(600)
    }
}
