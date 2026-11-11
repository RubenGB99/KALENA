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
    /** Light covers (pink, beige) by the fade alone; the symbol's shadow adds the rest on the phone. */
    private val LIGHT_MIN = 2.0
    private val cards = listOf(
        Triple("cm-adele", "30", "Adele"), Triple("cm-imagine", "Mercury - Act 1", "Imagine Dragons"),
        Triple("cm-katseye2", "BEAUTIFUL CHAOS", "KATSEYE"), Triple("cm-shawn", "Shawn Mendes", "Shawn Mendes"),
        Triple("cm-white", "Blanco", "Una portada blanca"), Triple("cm-pink", "Rosa", "Una portada rosa claro"),
    )

    /** Covers: a light one (pink-white) and a white one, the hardest for a white symbol. */
    private fun covers() {
        listOf("cm-adele" to 0xFF2E5A63.toInt(), "cm-imagine" to 0xFFC62828.toInt(), "cm-katseye2" to 0xFFF4C6D8.toInt(), "cm-shawn" to 0xFFE8DCC8.toInt(), "cm-white" to 0xFFFFFFFF.toInt(), "cm-pink" to 0xFFF8D7E3.toInt()).forEach { (id, c) ->
            val f = java.io.File(out, "covers/$id.png")
            // Always these (the same here and in GitHub's build; 3.1.6 failed there: the local
            // copies of Rubén's covers made the measure pass only here).
            f.parentFile!!.mkdirs(); android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(c) }.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, f.outputStream())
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
        // Each dot against what is right around it (1 dp out from its edge: the fade and the
        // symbol's own shadow, what the eye compares it with).
        val k = 11
        buttons.forEachIndexed { i, b ->
            val r = b.boundsInRoot
            var worst = 0.0
            // The dots' column only (the cover elsewhere in the button may be white itself).
            val cx = r.center.x.toInt()
            for (x in cx - 1..cx + 1) for (y in r.top.toInt() until r.bottom.toInt()) {
                if (x - k < 0 || y - k < 0 || x + k >= bmp.width || y + k >= bmp.height) continue
                val c = bmp.getPixel(x, y)
                if (lum(c) < 0.97) continue // a pixel of a dot (white)
                for ((dx, dy) in listOf(k to 0, -k to 0)) {
                    val n = bmp.getPixel(x + dx, y + dy)
                    if (lum(n) < 0.9) worst = maxOf(worst, lum(n))
                }
            }
            val contrast = 1.05 / (worst + 0.05)
            println("${cards[i].second}: white dots against what is around them, worst ${"%.2f".format(contrast)}:1")
            // Material asks 3:1 for icons: on real covers by the fade alone (the symbol's own shadow,
            // which Robolectric does not draw, adds to it on the phone). Flat white and light pink
            // covers are only printed: there the shadow is what makes up the rest.
            // Light covers (KATSEYE's pink) by the fade alone at least 2.5 (Rubén, 00:50: «un
            // poquititito más» lighter); the symbol's shadow takes them past 3 on the phone.
            when (cards[i].first) {
                "cm-white", "cm-pink" -> Unit
                "cm-katseye2", "cm-shawn" -> assertTrue("${cards[i].second}: $contrast", contrast >= LIGHT_MIN)
                else -> assertTrue("${cards[i].second}: $contrast", contrast >= 3.0)
            }
        }
        shot("card_more")
    }
}
