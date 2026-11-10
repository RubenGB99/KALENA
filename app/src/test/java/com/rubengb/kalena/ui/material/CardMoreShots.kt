package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import kotlin.math.pow

/**
 * Rubén, 11-nov, 00:25-00:35: the album cards' ⋮ without its circle and shadow, in white over a
 * soft fade from the corner (his option C). Light covers too (Imagine Dragons' red, KATSEYE's pink):
 * the white symbol has to read on all of them.
 */
@Config(qualifiers = "w383dp-h830dp-xxhdpi")
class CardMoreShots : MaterialShots() {
    private val cards = listOf(
        Triple("cv-adele", "30", "Adele"), Triple("cv-imagine", "Mercury - Act 1", "Imagine Dragons"),
        Triple("cv-katseye2", "BEAUTIFUL CHAOS", "KATSEYE"), Triple("cv-shawn", "Shawn Mendes", "Shawn Mendes"),
        Triple("cv-white", "Blanco", "Una portada blanca"), Triple("cv-pink", "Rosa", "Una portada rosa claro"),
    )

    /** Covers: a light one (pink-white) and a white one, the hardest for a white symbol. */
    private fun covers() {
        listOf("cv-adele" to 0xFF2E5A63.toInt(), "cv-imagine" to 0xFFC62828.toInt(), "cv-katseye2" to 0xFFF4C6D8.toInt(), "cv-shawn" to 0xFFE8DCC8.toInt(), "cv-white" to 0xFFFFFFFF.toInt(), "cv-pink" to 0xFFF8D7E3.toInt()).forEach { (id, c) ->
            val f = java.io.File(out, "covers/$id.png")
            if (!f.exists()) { f.parentFile!!.mkdirs(); android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(c) }.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, f.outputStream()) }
        }
    }

    @Test fun moreOverAFade() {
        covers()
        fakeServerCovers()
        setMaterial(0xFFB4635A.toInt()) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                cards.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { (id, t, a) ->
                            Column(Modifier.weight(1f)) {
                                CoverCard(t, a, pinned = false, downloaded = false,
                                    cover = { m -> Artwork(ArtworkRef(id, "t"), contentDescription = null, modifier = m, size = ArtSize.MEDIUM) },
                                    onOpen = {}, onLong = {}, onMore = {}, menu = {})
                            }
                        }
                    }
                }
            }
        }
        repeat(20) { Thread.sleep(80); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
        val buttons = compose.onAllNodesWithContentDescription("Más opciones").fetchSemanticsNodes()
        assertEquals(6, buttons.size)
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        fun lum(c: Int): Double {
            fun ch(v: Int) = (v / 255.0).let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
            return 0.2126 * ch(android.graphics.Color.red(c)) + 0.7152 * ch(android.graphics.Color.green(c)) + 0.0722 * ch(android.graphics.Color.blue(c))
        }
        // Behind the symbol: the ring of its 40-dp button around the dots (not the dots themselves).
        buttons.forEachIndexed { i, b ->
            val r = b.boundsInRoot
            val cx = r.center.x.toInt(); val cy = r.center.y.toInt(); val rad = (r.width / 2).toInt()
            val ring = (0 until 360 step 10).map { a ->
                val t = Math.toRadians(a.toDouble())
                bmp.getPixel((cx + rad * 0.8 * Math.cos(t)).toInt(), (cy + rad * 0.8 * Math.sin(t)).toInt())
            }
            val worst = ring.maxOf { lum(it) }
            val contrast = (1.05) / (worst + 0.05)
            println("${cards[i].second}: white on its fade, worst contrast ${"%.2f".format(contrast)}:1")
            // Material asks 3:1 for icons.
            assertTrue("${cards[i].second}: $contrast", contrast >= 3.0)
        }
        shot("card_more")
    }
}
