package com.rubengb.kalena.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.player.QueueEntry
import com.rubengb.kalena.player.withStableKeys
import com.rubengb.kalena.ui.theme.ImmersiveShapes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Moving a song of Inmersivo's queue, frame by frame (16 ms): picked up by its handle, dragged down
 * past two songs (by its handle, and holding the row upwards), let go; the player (a stand-in that moves like Media3's moveMediaItem) answers
 * three frames later. Each frame's picture goes to app/build/queue-drag and every row's top (dp) to
 * rows.csv, measured by a script. Only with KALENA_RENDER set.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class QueueDragRenderTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val album = PlaybackContext(ContextType.ALBUM, "a", "Álbum")
    private var songs = List(10) { song(it) }
    private var state by mutableStateOf(stateOf(songs))
    private var pendingMove: Pair<Int, Int>? = null
    private var options = 0

    private fun song(n: Int) = Song(
        id = "s$n", title = "Canción $n", artists = listOf(ArtistRef(null, "Artista $n")), albumArtist = null, album = null, albumId = null,
        durationMs = 200_000, trackNumber = null, discNumber = null, year = null, artwork = null, isFavorite = false,
        playCount = 0, container = null, trackGainDb = null, albumGainDb = null, hasLyrics = null,
    )

    private fun stateOf(list: List<Song>) = PlayerUiState(
        currentIndex = 0,
        currentContext = album,
        queue = list.mapIndexed { i, s -> QueueEntry(i, s, album) }.withStableKeys(),
    )

    private val player = object : QueueActions {
        override fun move(from: Int, to: Int) { pendingMove = from to to }
        override fun skipTo(index: Int) {}
        override fun removeAt(index: Int) {}
        override fun clearPlayed() {}
        override fun clearUpcoming() {}
        override fun setShuffle(on: Boolean) {}
        override fun cycleRepeat() {}
        override fun setContinuous(on: Boolean) {}
    }

    private val out = File("build/queue-drag").apply { mkdirs() }

    /** Each frame: its phase and every song's top (dp), null when not on screen. */
    private val tops = mutableListOf<Pair<String, List<Float?>>>()
    private val rows = StringBuilder("frame,phase," + (0 until 10).joinToString(",") { "s$it" } + "\n")
    private var n = 0

    private fun frame(phase: String) {
        val view = compose.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        val small = android.graphics.Bitmap.createScaledBitmap(bmp, view.width / 3, view.height / 3, true)
        File(out, "%03d_%s.png".format(n, phase)).outputStream().use { small.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        val density = compose.activity.resources.displayMetrics.density
        val now = (0 until 10).map { i ->
            runCatching { compose.onNodeWithText("Canción $i", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top / density }.getOrNull()
        }
        tops += phase to now
        rows.append("$n,$phase,${now.joinToString(",") { t -> t?.let { "%.1f".format(it) } ?: "" }}\n")
        n++
    }

    private fun step(phase: String, touch: (androidx.compose.ui.test.TouchInjectionScope.() -> Unit)? = null) {
        touch?.let { compose.onRoot().performTouchInput(it) }
        compose.mainClock.advanceTimeBy(16)
        compose.waitForIdle()
        frame(phase)
    }

    @Test fun dragDownTwoSongs() = drag(song = 2, byHandle = true, rows = 3f, endsAt = 4)

    /** Held by the row itself (no handle), up past two songs. */
    @Test fun holdUpTwoSongs() = drag(song = 6, byHandle = false, rows = -2.5f, endsAt = 4)

    /**
     * Picks [song] up (by its handle, or holding the row), drags it [rows] rows (58 dp each; up when
     * negative) over 30 frames and lets go; it must end where song [endsAt] was.
     */
    private fun drag(song: Int, byHandle: Boolean, rows: Float, endsAt: Int) {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        out.listFiles()?.forEach { it.delete() }
        // The covers ask the app's container for animated covers (none here: no cover is set).
        val container = com.rubengb.kalena.di.AppContainer(compose.activity.application)
        compose.setContent {
            CompositionLocalProvider(LocalReform provides true, com.rubengb.kalena.ui.navigation.LocalAppContainer provides container) {
                Box(Modifier.fillMaxSize().background(Color(0xFF2C3E50)).padding(horizontal = 24.dp).padding(top = 60.dp)) {
                    QueueList(state, player, continuous = false, immersiveMode = true, onOptions = { options++ }, sideInset = ImmersiveShapes.SIDE_MARGIN - 24.dp)
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        frame("rest")
        val density = compose.activity.resources.displayMetrics.density
        val title = compose.onNodeWithText("Canción $song", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        // Its handle 30 dp from the right edge, or the middle of the row.
        val at = Offset(if (byHandle) compose.activity.window.decorView.width - 30 * density else 200 * density, title.top + 18 * density)
        step("down") { down(at) }
        // Holding the row: picked up after the long press (≈ 0.5 s).
        if (!byHandle) repeat(40) { step("press") }
        val perFrame = rows * 58f * density / 30
        repeat(30) { step("drag") { moveBy(Offset(0f, perFrame)) } }
        repeat(6) { step("hold") }
        step("up") { up() }
        repeat(60) { i ->
            if (i == 2) pendingMove?.let { (from, to) ->
                songs = songs.toMutableList().apply { add(to, removeAt(from)) }
                state = stateOf(songs)
                pendingMove = null
            }
            step("after")
        }
        File(out, "rows.csv").writeText(this.rows.toString())

        val dir = if (rows > 0) 1f else -1f
        // The song held follows the finger (≈ 5 dp a frame) without falling back or jumping ahead.
        val held = tops.map { it.second[song]!! }
        tops.indices.filter { tops[it].first == "drag" }.drop(1).forEach { i ->
            val step = (held[i] - held[i - 1]) * dir
            assertTrue("Frame $i: the held song moved $step dp", step in 0f..8f)
        }
        // Let go, it glides into its new place without jumping or going past it.
        tops.indices.filter { tops[it].first == "after" }.forEach { i ->
            val step = (held[i] - held[i - 1]) * dir
            assertTrue("Frame $i: settling moved $step dp", step in -6f..0.5f)
        }
        assertEquals(tops.first().second[endsAt]!!, held.last(), 0.6f)
        assertEquals("Moving it opens no options", 0, options)
        // No other row jumps: at most a spring's step from one frame to the next.
        for (other in 0 until 10) {
            if (other == song) continue
            tops.indices.drop(1).forEach { i ->
                val a = tops[i - 1].second[other] ?: return@forEach
                val b = tops[i].second[other] ?: return@forEach
                assertTrue("Frame $i: song $other jumped ${b - a} dp", kotlin.math.abs(b - a) <= 20f)
            }
        }
    }
}
