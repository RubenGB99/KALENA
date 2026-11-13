package com.rubengb.kalena.ui.material

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.player.LocalPlayerMorph
import com.rubengb.kalena.ui.player.PlayerMorph
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rubén's video of 12-nov, 22:23: in the player, swiping the cover a little and letting go without
 * changing song, the next song's cover, peeking beside it, blinked (off as the spring passed the
 * middle, on again as it came back, off at the end). Measured here frame by frame: how much of the
 * next cover (green; the one playing is blue) is seen.
 */
class PlayerSwipeShots : MaterialShots() {
    private fun greens(): Int {
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        var n = 0
        for (y in 0 until bmp.height step 3) for (x in 0 until bmp.width step 3) {
            val c = bmp.getPixel(x, y)
            val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
            if (g > r + 50 && g > b + 30) n++
        }
        bmp.recycle()
        return n
    }

    private fun blueCentre(): Offset {
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        var x0 = Int.MAX_VALUE; var x1 = -1; var y0 = Int.MAX_VALUE; var y1 = -1
        for (y in 0 until bmp.height step 4) for (x in 0 until bmp.width step 4) {
            val c = bmp.getPixel(x, y)
            val r = (c shr 16) and 0xFF; val b = c and 0xFF
            if (b > r + 50) { x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y) }
        }
        bmp.recycle()
        assertTrue("the cover playing is drawn", x1 > 0)
        return Offset((x0 + x1) / 2f, (y0 + y1) / 2f)
    }

    @Test fun letGoWithoutChangingSongTheNextCoverDoesNotBlink() {
        fakeServerCovers()
        val now = song("Prueba Azul", "Kalena Pruebas").copy(artwork = art("swipe_now", 215f))
        val next = song("Prueba Naranja", "Kalena Pruebas").copy(id = "s-next", artwork = art("swipe_next_green", 110f))
        queue(listOf(now, next), 0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            val morph = remember { PlayerMorph() }
            LaunchedEffect(Unit) { morph.progress.snapTo(1f) }
            CompositionLocalProvider(LocalNavigator provides navigator, LocalPlayerMorph provides morph) {
                MaterialPlayerScreen(onCollapse = {}, hideArt = { false }, onArt = {})
            }
        }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        assertTrue("at rest the next cover is not seen", greens() == 0)
        val at = blueCentre()
        // A short, slow swipe to the left (less than a quarter of the cover), and let go.
        compose.onRoot().performTouchInput { down(at) }
        for (k in 1..12) {
            compose.onRoot().performTouchInput { moveTo(at + Offset(-14f * k, 0f)) }
            compose.mainClock.advanceTimeBy(16)
        }
        // Held still a moment (no fling).
        repeat(6) { compose.onRoot().performTouchInput { moveTo(at + Offset(-168f, 0f)) }; compose.mainClock.advanceTimeBy(16) }
        val held = greens()
        if (System.getProperty("shots") != null) shot("player_swipe_held")
        assertTrue("the next cover peeks in while swiping ($held)", held > 0)
        compose.onRoot().performTouchInput { up() }
        val seen = ArrayList<Int>()
        val audit = com.rubengb.kalena.ui.FrameAudit(24)
        repeat(60) { k ->
            compose.mainClock.advanceTimeBy(16)
            seen += greens()
            compose.onRoot().captureToImage().asAndroidBitmap().let { audit.add(it); it.recycle() }
            if (System.getProperty("shots") != null && k % 2 == 0) shot("player_swipe_back_%02d".format(k))
        }
        java.io.File(out, "player_swipe_back.txt").writeText(seen.joinToString("\n"))
        // Nothing on the screen blinks (the auditor every animation goes through).
        val blinks = audit.blinks()
        java.io.File(out, "player_swipe_back_blinks.txt").writeText(blinks.joinToString("\n"))
        assertTrue("blinks: $blinks", blinks.isEmpty())
        // Going back: it only ever fades out, never comes on again.
        for (k in 1 until seen.size) assertTrue("the next cover comes on again at frame $k: $seen", seen[k] <= seen[k - 1] + maxOf(2, held / 50))
        assertTrue("at rest again it is gone: $seen", seen.last() == 0)
        // And is not switched off at once either (from where the finger left it, in more than 2 frames).
        assertTrue("it fades out, not off at once: $seen", seen.take(2).all { it > 0 })
    }
}
