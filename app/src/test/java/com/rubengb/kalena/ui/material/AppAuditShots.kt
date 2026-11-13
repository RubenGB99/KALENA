package com.rubengb.kalena.ui.material

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.rubengb.kalena.ui.FrameAudit
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.MainScaffold
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rubén, 12-nov, 23:04: the audit of every animation. The whole app (MainScaffold) with a song
 * (its cover blue): the player opening from the mini-player and closing with «atrás», frame by
 * frame. Nothing blinks ([FrameAudit]), the cover is in every frame and it travels smoothly.
 */
open class AppAuditShots : MaterialShots() {
    protected open val layoutClass = LayoutClass.COMPACT
    /** The screen mode as on the device: a tablet runs Kalena in «Tablet» (the player in the side panel). */
    protected open val mode = com.rubengb.kalena.data.settings.ScreenMode.MOBILE

    private fun blueBox(bmp: android.graphics.Bitmap): android.graphics.Rect? {
        var r: android.graphics.Rect? = null
        for (y in 0 until bmp.height step 4) for (x in 0 until bmp.width step 4) {
            val c = bmp.getPixel(x, y)
            val rr = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
            if (b > rr + 50 && b > g + 20) { if (r == null) r = android.graphics.Rect(x, y, x, y) else r.union(x, y) }
        }
        return r
    }

    /** Points of the screen (shares of it) whose brightness is followed frame by frame. */
    private val spots = listOf(0.30f to 0.15f, 0.30f to 0.50f, 0.50f to 0.92f, 0.62f to 0.30f)
    private val light = ArrayList<IntArray>()

    /** Brightness of a grey (a background; the window was one), −1 for a colour (the cover going by). */
    private fun lum(c: Int): Int {
        val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
        if (maxOf(r, g, b) - minOf(r, g, b) > 24) return -1
        return (r * 3 + g * 6 + b) / 10
    }

    private fun record(name: String, n: Int, audit: FrameAudit): List<android.graphics.Rect?> {
        val out = ArrayList<android.graphics.Rect?>()
        light.clear()
        repeat(n) { k ->
            compose.mainClock.advanceTimeBy(16)
            compose.onRoot().captureToImage().asAndroidBitmap().recycle()
            val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
            audit.add(bmp)
            out += blueBox(bmp)
            light += IntArray(spots.size) { i -> lum(bmp.getPixel((spots[i].first * bmp.width).toInt(), (spots[i].second * bmp.height).toInt())) }
            bmp.recycle()
            if (k % 8 == 0) System.gc()
            if (System.getProperty("shots") != null && (k < 12 || k % 3 == 0 || System.getProperty("photo") != null)) shot("%s_%s_%02d".format(name, layoutClass, k))
        }
        return out
    }

    private fun check(name: String, boxes: List<android.graphics.Rect?>, audit: FrameAudit) {
        val blinks = audit.blinks()
        java.io.File(out, "${name}_${layoutClass}_blinks.txt").writeText(blinks.joinToString("\n"))
        java.io.File(out, "${name}_${layoutClass}.txt").writeText(boxes.withIndex().joinToString("\n") { (i, b) -> "$i ${b?.flattenToString()}" })
        if (System.getProperty("photo") != null) return
        assertTrue("$name: blinks: $blinks", blinks.isEmpty())
        // Nothing lighter on the way than before and after (Rubén's video of 13-nov, 01:43: a
        // lighter window showed while the tablet's player went to the whole screen).
        // (Only from one open player to the other: opening, the box starts as the mini, lighter.)
        if (name.contains("screen")) for (i in spots.indices) {
            if (light.first()[i] < 0 || light.last()[i] < 0) continue
            val most = maxOf(light.first()[i], light.last()[i]) + 6
            val over = light.withIndex().filter { it.value[i] > most }.map { "${it.index}:${it.value[i]}" }
            assertTrue("$name: lighter on the way at ${spots[i]} than before and after ($most): $over", over.isEmpty())
        }
        val none = boxes.withIndex().filter { it.value == null }.map { it.index }
        assertTrue("$name: frames with no cover: $none", none.isEmpty())
        val w = compose.onRoot().captureToImage().width
        val biggest = boxes.maxOf { it!!.width() }
        for (k in 1 until boxes.size) {
            val a = boxes[k - 1]!!; val b = boxes[k]!!
            val move = kotlin.math.hypot((b.exactCenterX() - a.exactCenterX()).toDouble(), (b.exactCenterY() - a.exactCenterY()).toDouble())
            assertTrue("$name: the cover jumps at frame $k: ${a.flattenToString()} → ${b.flattenToString()}", move < w / 6.0)
            assertTrue("$name: its size jumps at frame $k: ${a.width()} → ${b.width()}", kotlin.math.abs(b.width() - a.width()) < 0.15f * biggest + 8)
        }
    }

    @Test fun playerOpensAndCloses() {
        fakeServerCovers()
        // (Recording a video with a real cover, -Pphoto: served for «zz_green», nothing measured.)
        val photo = System.getProperty("photo") != null
        playing(song("Prueba Azul", "Kalena Pruebas").copy(artwork = if (photo) com.rubengb.kalena.domain.model.ArtworkRef("zz_green", "t") else art("audit_now_blue", 215f)), isPlaying = false)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        var back: androidx.activity.OnBackPressedDispatcher? = null
        setMaterial(0xFFE91E63.toInt()) {
            back = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            MainScaffold(layoutClass, open, mode)
        }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        val opening = FrameAudit(24)
        compose.runOnIdle { open.value = 1 }
        val o = record("app_player_open", 50, opening)
        check("player opening", o, opening)
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        if (mode == com.rubengb.kalena.data.settings.ScreenMode.TABLET) {
            // The side panel to the whole screen and back.
            val toFull = FrameAudit(24)
            compose.onNodeWithContentDescription("Pantalla completa").performClick()
            val f = record("app_player_full", 50, toFull)
            check("panel to full screen", f, toFull)
            repeat(10) { compose.mainClock.advanceTimeBy(100) }
            val toPanel = FrameAudit(24)
            compose.onNodeWithContentDescription("Reducir").performClick()
            val b = record("app_player_panel", 50, toPanel)
            check("full screen to panel", b, toPanel)
            repeat(10) { compose.mainClock.advanceTimeBy(100) }
        }
        val closing = FrameAudit(24)
        compose.runOnUiThread { back!!.onBackPressed() }
        val c = record("app_player_close", 50, closing)
        check("player closing", c, closing)
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class AppAuditTabletShots : AppAuditShots() {
    override val layoutClass = LayoutClass.EXPANDED
    override val mode = com.rubengb.kalena.data.settings.ScreenMode.TABLET
}
