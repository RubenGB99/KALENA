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
import com.rubengb.kalena.ui.FrameAudit
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.player.LocalPlayerMorph
import com.rubengb.kalena.ui.player.PlayerMorph
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rubén, 12-nov, 23:04: the audit of every animation. The player's song changes, frame by frame:
 * with the button (or a song ending), swiping it all the way, and back. Nothing blinks
 * ([FrameAudit]), a cover is always there, and the new one ends in the middle.
 * The covers: the one playing blue, the next green, the previous orange.
 */
open class PlayerAuditShots : MaterialShots() {
    protected open val layoutClass = LayoutClass.COMPACT
    private val songs by lazy {
        listOf(
            song("Prueba Naranja", "Kalena Pruebas").copy(id = "s-prev", artwork = art("audit_prev_orange", 28f)),
            song("Prueba Azul", "Kalena Pruebas").copy(id = "s-now", artwork = art("audit_now_blue", 215f)),
            song("Prueba Verde", "Kalena Pruebas").copy(id = "s-next", artwork = art("audit_next_green", 110f)),
        )
    }

    private fun show(index: Int) {
        fakeServerCovers()
        // No service here: asking the player for the next song waits on a connection that never comes.
        com.rubengb.kalena.player.PlayerConnection::class.java.getDeclaredField("future").apply { isAccessible = true }
            .set(container.player, com.google.common.util.concurrent.SettableFuture.create<androidx.media3.session.MediaController>())
        queue(songs, index)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            val morph = remember { PlayerMorph() }
            LaunchedEffect(Unit) { morph.progress.snapTo(1f) }
            CompositionLocalProvider(LocalNavigator provides navigator, LocalPlayerMorph provides morph, LocalLayoutClass provides layoutClass) {
                MaterialPlayerScreen(onCollapse = {}, hideArt = { false }, onArt = {})
            }
        }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
    }

    private enum class Hue { BLUE, GREEN, ORANGE }

    /**
     * [bright]: only a cover's light part (its strongest channel 150 or more). The new Material's
     * stage behind the player takes the cover's colour (16-nov), at most ~120 in its strongest
     * channel: followed frame by frame, the whole screen would turn into the green «cover» as
     * the stage goes to the next song's colour. (Its own fade is checked by [FrameAudit].)
     */
    private fun hue(c: Int, bright: Boolean = false): Hue? {
        val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
        if (bright && maxOf(r, g, b) < 150) return null
        return when {
            b > r + 50 && b > g + 20 -> Hue.BLUE
            g > r + 50 && g > b + 30 -> Hue.GREEN
            r > b + 60 && g > b + 25 && r > 120 -> Hue.ORANGE
            else -> null
        }
    }

    /** Each cover's box in the frame (sampled every 4 px), by its colour. */
    private fun boxes(bmp: android.graphics.Bitmap, bright: Boolean = false): Map<Hue, android.graphics.Rect> {
        val out = HashMap<Hue, android.graphics.Rect>()
        for (y in 0 until bmp.height step 4) for (x in 0 until bmp.width step 4) {
            val h = hue(bmp.getPixel(x, y), bright) ?: continue
            val r = out.getOrPut(h) { android.graphics.Rect(x, y, x, y) }
            r.union(x, y)
        }
        return out
    }

    private class Frame(val boxes: Map<Hue, android.graphics.Rect>)

    private fun record(name: String, n: Int, audit: FrameAudit): List<Frame> {
        val list = ArrayList<Frame>()
        repeat(n) { k ->
            compose.mainClock.advanceTimeBy(16)
            // (Robolectric only: the first capture after the clock moves can miss what was just
            // drawn, see CardCoverShots.frame; one thrown away.)
            compose.onRoot().captureToImage().asAndroidBitmap().recycle()
            if (true) compose.onRoot().captureToImage().asAndroidBitmap().recycle()
            val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
            audit.add(bmp)
            list += Frame(boxes(bmp, bright = true))
            bmp.recycle()
            // (The tablet's frames are big: the container's memory ran out without this.)
            if (k % 8 == 0) System.gc()
            if (System.getProperty("shots") != null && (k < 16 || k % 2 == 0)) shot("%s_%s_%02d".format(name, layoutClass, k))
        }
        return list
    }

    private fun check(name: String, frames: List<Frame>, audit: FrameAudit, ends: Hue) {
        val blinks = audit.blinks()
        java.io.File(out, "${name}_${layoutClass}_blinks.txt").writeText(blinks.joinToString("\n"))
        java.io.File(out, "${name}_${layoutClass}.txt").writeText(frames.withIndex().joinToString("\n") { (i, f) -> "$i " + f.boxes.entries.joinToString(" ") { "${it.key}=${it.value.flattenToString()}" } })
        assertTrue("$name: blinks: $blinks", blinks.isEmpty())
        // A cover in every frame (never a frame with none).
        val empty = frames.withIndex().filter { it.value.boxes.isEmpty() }.map { it.index }
        assertTrue("$name: frames with no cover: $empty", empty.isEmpty())
        // Each cover moves on smoothly: its middle less than a sixth of the screen a frame.
        val w = compose.onRoot().captureToImage().width
        for (h in Hue.values()) {
            val seen = frames.map { it.boxes[h] }
            for (k in 1 until seen.size) {
                val a = seen[k - 1] ?: continue; val b = seen[k] ?: continue
                // (A cover coming into the screen or leaving it grows or shrinks at its edge.)
                if (a.width() < 40 || b.width() < 40) continue
                val move = kotlin.math.abs(b.exactCenterX() - a.exactCenterX())
                assertTrue("$name: $h jumps at frame $k: ${a.flattenToString()} → ${b.flattenToString()}", move < w / 6f)
            }
        }
        // It ends with the new song's cover, alone, in the middle.
        val last = frames.last().boxes
        assertTrue("$name: ends with $ends alone: ${last.keys}", last.keys == setOf(ends))
    }

    /** Where the carousel ends (it fades out over the 24 dp beside the cover): both its sides. */
    private fun edges(): List<Int> {
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        val b = boxes(bmp)[Hue.BLUE]
        val d = compose.onRoot().fetchSemanticsNode().layoutInfo.density.density
        bmp.recycle()
        return if (b == null) emptyList() else listOf((b.left - 24 * d).toInt(), (b.right + 24 * d).toInt())
    }

    private fun centre(): Offset {
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        val b = boxes(bmp)[Hue.BLUE]!!
        bmp.recycle()
        return Offset(b.exactCenterX(), b.exactCenterY())
    }

    @Test fun nextWithTheButton() {
        show(1)
        val audit = FrameAudit(24, edges())
        compose.runOnIdle { queue(songs, 2) }
        val frames = record("player_next_button", 60, audit)
        check("next with the button", frames, audit, Hue.GREEN)
    }

    @Test fun previousWithTheButton() {
        show(1)
        val audit = FrameAudit(24, edges())
        compose.runOnIdle { queue(songs, 0) }
        val frames = record("player_prev_button", 60, audit)
        check("previous with the button", frames, audit, Hue.ORANGE)
    }

    @Test fun swipedAllTheWayToTheNext() {
        show(1)
        val at = centre()
        val ed = edges()
        val audit = FrameAudit(24, ed)
        val frames = ArrayList<Frame>()
        compose.onRoot().performTouchInput { down(at) }
        // Past half the cover, slowly, then let go: the player goes to the next song.
        for (k in 1..16) {
            compose.onRoot().performTouchInput { moveTo(at + Offset(-28f * k, 0f)) }
            frames += record("player_swipe_next_drag$k", 1, audit)
        }
        repeat(3) { compose.onRoot().performTouchInput { moveTo(at + Offset(-28f * 16, 0f)) }; frames += record("player_swipe_next_hold", 1, audit) }
        compose.onRoot().performTouchInput { up() }
        // (No service here: the song changes as the player would after it.)
        compose.runOnIdle { queue(songs, 2) }
        frames += record("player_swipe_next", 60, audit)
        check("swiped to the next", frames, audit, Hue.GREEN)
        // Never over what is beside the cover (on the tablet, the title, the bar and the buttons):
        // the next cover only within its column, which ends 24 dp past the cover.
        val edge = ed.last()
        val over = frames.withIndex().filter { (_, f) -> (f.boxes[Hue.GREEN]?.right ?: 0) > edge + 4 }.map { it.index }
        assertTrue("swiped to the next: the next cover goes past its column (x > $edge) at frames $over", over.isEmpty())
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class PlayerAuditTabletShots : PlayerAuditShots() {
    override val layoutClass = LayoutClass.EXPANDED
}
