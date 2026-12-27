package com.rubengb.kalena.watch

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import com.rubengb.kalena.wearlink.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Today's screens and the proposals, drawn as a 226 dp round watch, at twice its density to look at them closely. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w226dp-h226dp-round-watch-640dpi")
class WatchTrialShots {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val out = File("build/watch-screens").apply { mkdirs() }

    @Test fun all() {
        val dir = System.getenv("WATCH_COVERS"); assumeTrue(dir != null)
        fun art(n: String) = BitmapFactory.decodeFile("$dir/$n.png").asImageBitmap()
        val rows = listOf(
            TrialRow("Tu mezcla diaria", "Tate McRae, Dua Lipa y más", art("futurenostalgia")), TrialRow("The Life of a Showgirl", "Taylor Swift", art("Showgirl")),
            TrialRow("So Close To What", "Tate McRae", art("soclosedeluxe")), TrialRow("Mercury", "Imagine Dragons", art("Mercury")), TrialRow("reputation", "Taylor Swift", art("reputation")),
        )
        val songs = listOf("Wake Up" to "2:40", "Nice to Meet You" to "2:54", "Eyes Closed" to "3:23", "Take Me to the Beach" to "2:36")
        val d = TrialData("Eyes Closed", "Imagine Dragons", "LOOM", art("LOOM"), Color(0xFF6B3423), Color(0xFF24100A), Color(0xFFFFB59C), Color(0xFF55200E), rows, songs)
        val state = WearState(songId = "3", title = d.title, artist = d.artist, isPlaying = true, artKey = "k", positionMs = 85_000, positionAt = System.currentTimeMillis(), durationMs = 203_000, artColor = 0xFFE0603A.toInt(), accentColor = 0xFFFFB59C.toInt(), contextKind = WearKind.ALBUM, contextId = "a")
        val ids = listOf("m", "s", "c", "y", "r")
        val ui = WatchUi(
            state = state, stateAt = System.currentTimeMillis(), art = d.art, artKey = "k",
            home = listOf(WearSection("Hecho para ti", rows.mapIndexed { i, r -> WearItem(WearKind.ALBUM, ids[i], r.title, r.sub) })),
            playlist = PlaylistPage("a", "LOOM", songs.mapIndexed { i, s -> WearItem(WearKind.SONG, "${i + 1}", s.first, d.artist, track = i + 1) }, 9, 0, false, WearKind.ALBUM, d.artist),
        )
        val covers = CoverSource(ids.mapIndexed { i, id -> "${WearKind.ALBUM}:$id" to rows[i].art }.toMap() + ("${WearKind.ALBUM}:a" to d.art)) { _, _ -> }
        val which = mutableStateOf("")
        compose.setContent {
            CompositionLocalProvider(LocalCovers provides covers) { WatchTheme { Box(Modifier.fillMaxSize().background(Color.Black)) {
                androidx.compose.runtime.key(which.value) { when (which.value) {
                    "hoy_1" -> PlayerControls(ui, state, false, Modifier.fillMaxSize(), {}, {}, {}, {}, {}, {})
                    "hoy_2" -> MainScreen(ui, androidx.compose.foundation.lazy.rememberLazyListState(), {}, {}, {}, {}, {}, {}, {}, {}, {}, page = androidx.compose.runtime.remember { mutableStateOf(ImmersivePage.START) })
                    "hoy_3" -> PlaylistScreen(ui, { _, _, _ -> }, {})
                    "p1_1" -> TrialPlayer1(d); "p2_1" -> TrialPlayer2(d); "p3_1" -> TrialPlayer3(d)
                    "p1_2" -> TrialHome1(d); "p2_2" -> TrialHome2(d); "p3_2" -> TrialHome3(d)
                    "p1_3" -> TrialAlbum(d, 1); "p2_3" -> TrialAlbum(d, 2); "p3_3" -> TrialAlbum(d, 3)
                } }
            } } }
        }
        compose.mainClock.autoAdvance = false
        for (k in listOf("hoy", "p1", "p2", "p3")) for (n in 1..3) {
            compose.runOnUiThread { which.value = "${k}_$n" }
            repeat(40) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(32) }
            val v = compose.activity.window.decorView
            val b = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
            compose.runOnUiThread { v.draw(android.graphics.Canvas(b)) }
            File(out, "${k}_$n.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
