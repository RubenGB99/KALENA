package com.rubengb.kalena.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Inmersivo's lyrics with the controls under them (LyricsChrome): the controls fade away and come
 * back, frame by frame (16 ms), with the real lyrics view. The frames go to app/build/lyrics-chrome
 * and are measured by a script: no line of the lyrics may move. Only with KALENA_RENDER set.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class LyricsChromeRenderTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private var visible by mutableStateOf(true)

    private val lyrics = Lyrics(
        lines = List(30) { LyricLine("Línea $it de la letra", startMs = it * 4_000L, cues = emptyList()) },
        sync = LyricsSync.LINE,
        source = "prueba",
    )

    /** As FullPlayer lays the lyrics out in Inmersivo: header, lyrics, and the controls in their room. */
    @Composable
    private fun Harness() {
        val chrome = rememberLyricsChrome(visible, calm = false)
        Column(Modifier.fillMaxSize().background(BACKGROUND)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().height(72.dp).background(HEADER))
                    val room = with(LocalDensity.current) { chrome.room.toDp() }
                    SyncedLyrics(
                        lyrics = lyrics,
                        textScale = 1f,
                        reduceMotion = true,
                        highlight = false,
                        karaoke = false,
                        positionNow = { 0L },
                        isPlaying = { false },
                        onSeek = {},
                        modifier = Modifier.weight(1f).extendLyricsBelow(room),
                        contentPadding = PaddingValues(bottom = room),
                        coveredBelow = { chrome.covered(below = 0f) },
                    )
                }
            }
            LyricsChromeBox(chrome, visible, calm = false) {
                Box(Modifier.fillMaxWidth().height(260.dp).background(CONTROLS))
            }
        }
    }

    private val out = File("build/lyrics-chrome").apply { mkdirs() }

    private fun frame(name: String) {
        val view = compose.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        val small = android.graphics.Bitmap.createScaledBitmap(bmp, view.width / 3, view.height / 3, true)
        File(out, "$name.png").outputStream().use { small.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun frames(prefix: String, count: Int) {
        for (i in 0 until count) {
            frame("%s_%03d".format(prefix, i))
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
        }
    }

    @Test fun hideAndShow() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        out.listFiles()?.forEach { it.delete() }
        compose.setContent { Harness() }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        frame("start")
        visible = false
        frames("hide", 30)
        visible = true
        frames("show", 30)
        // Hidden and shown again halfway.
        visible = false
        frames("half", 10)
        visible = true
        frames("back", 30)
    }

    private companion object {
        val BACKGROUND = Color(0xFF1E2A3A)
        val HEADER = Color(0xFF00C000)
        val CONTROLS = Color(0xFFFF0000)
    }
}
