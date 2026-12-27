package com.rubengb.kalena.ui.material

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The bottom of 3.18.5 moving, for a video: folding, another song, another section, the player opening. The finger's place goes to a text. */
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
open class BarFilmShots : LibraryListShots() {
    override val coverColours = true
    override val only: String? = "zfilm"
    private var n = 0
    private var finger: Offset? = null
    private val where = StringBuilder()

    private fun film(times: Int) = repeat(times) {
        Thread.sleep(4); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(32)
        val whole = compose.onRoot().captureToImage().asAndroidBitmap()
        val b = if (tablet) android.graphics.Bitmap.createScaledBitmap(whole, 1600, 1600 * whole.height / whole.width, true).also { whole.recycle() } else whole
        java.io.File(out, "barra_%s_%03d.jpg".format(if (tablet) "tab" else "movil", n++)).outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, it) }
        b.recycle(); if (n % 25 == 0) System.gc(); where.append(finger?.let { "${it.x} ${it.y}" } ?: "-").append('\n')
    }

    private fun drag(from: Offset, by: Offset, steps: Int) {
        var p = from; finger = p; compose.onRoot().performTouchInput { down(p) }; film(2)
        val e = { x: Float -> x * x * (3 - 2 * x) }
        for (s in 1..steps) { val d = by * (e(s / steps.toFloat()) - e((s - 1) / steps.toFloat())); p += d; finger = p; compose.onRoot().performTouchInput { moveBy(d) }; film(1) }
        compose.onRoot().performTouchInput { up() }; finger = null
    }

    private fun touch(name: String) {
        val at = compose.onAllNodesWithContentDescription(name).let { if (name == "Biblioteca") it.onLast() else it.onFirst() }.fetchSemanticsNode().boundsInRoot.center
        finger = at; compose.onRoot().performTouchInput { down(at) }; film(3); compose.onRoot().performTouchInput { up() }; finger = null
    }

    @Test fun zfilm() {
        assumeTrue(System.getProperty("shots") != null && System.getenv("KALENA_REAL_COVERS") != null)
        val at = container.player.javaClass.getDeclaredField("_position").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") (at.get(container.player) as kotlinx.coroutines.flow.MutableStateFlow<Long>).value = 84_000L
        app(); compose.mainClock.autoAdvance = false; film(14)
        val w = compose.onRoot().fetchSemanticsNode().size
        // Down the list: it folds; up: it opens again.
        drag(Offset(w.width * 0.18f, w.height * 0.62f), Offset(0f, -430f), 18); film(30)
        drag(Offset(w.width * 0.18f, w.height * 0.35f), Offset(0f, 300f), 16); film(30)
        // Another song, another cover: the colour goes with it.
        val f = art("filmnext", 200f); java.io.File(System.getenv("KALENA_REAL_COVERS")!!, "OASIS.png").copyTo(java.io.File(out, "covers/filmnext.png"), true)
        playing(song("La canción", "Bad Bunny").copy(id = "filmnext", artwork = f), isPlaying = true); film(40)
        // Another section and back.
        touch("Buscar"); film(26); touch("Biblioteca"); film(26)
        // The player, up and down.
        val mini = compose.onAllNodesWithContentDescription("Siguiente").onFirst().fetchSemanticsNode().boundsInRoot.center - Offset(300f, 0f)
        finger = mini; compose.onRoot().performTouchInput { down(mini) }; film(2); compose.onRoot().performTouchInput { up() }; finger = null; film(34)
        val back = Offset(w.width * (if (tablet) 0.8f else 0.5f), w.height * 0.2f)
        drag(back, Offset(0f, w.height * 0.4f), 12); film(36)
        java.io.File(out, "barra_${if (tablet) "tab" else "movil"}.txt").writeText(where.toString())
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class BarFilmTabletShots : BarFilmShots() { override val tablet = true }
