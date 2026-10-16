package com.rubengb.kalena.ui

import com.rubengb.kalena.ui.theme.ambientDim
import com.rubengb.kalena.ui.theme.backgroundColor
import com.rubengb.kalena.ui.theme.boxBlur
import com.rubengb.kalena.ui.theme.STRIP_COLUMNS
import com.rubengb.kalena.ui.theme.STRIP_ROWS
import com.rubengb.kalena.ui.theme.edgeColor
import com.rubengb.kalena.ui.theme.edgeStrip
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The ambient background under the full-screen cover (Jorge's note of 13-oct, evening). */
class CoverEdgeTest {
    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun aLightAmbientIsDarkenedMoreThanADarkOne() {
        val light = IntArray(16) { argb(240, 240, 230) }
        val dark = IntArray(16) { argb(20, 30, 60) }
        assertTrue(ambientDim(light, 4, 4) > ambientDim(dark, 4, 4))
        // Always somewhat darkened, never black.
        assertEquals(0.3f, ambientDim(dark, 4, 4), 0.001f)
        assertTrue(ambientDim(light, 4, 4) <= 0.85f)
    }

    @Test
    fun theLightestPatchBehindTheControlsDecides() {
        // Dark everywhere but one white patch low down: darkened as for white.
        val pixels = IntArray(16) { argb(20, 30, 60) }
        pixels[15] = argb(255, 255, 255)
        assertEquals(ambientDim(IntArray(16) { argb(255, 255, 255) }, 4, 4), ambientDim(pixels, 4, 4), 0.001f)
    }

    @Test
    fun theBlurSpreadsAColourEvenly() {
        // A single white dot on black spreads into its neighbours and loses its peak.
        val w = 9
        val h = 9
        val pixels = IntArray(w * h) { argb(0, 0, 0) }
        pixels[4 * w + 4] = argb(255, 255, 255)
        boxBlur(pixels, w, h, 1)
        val centre = pixels[4 * w + 4] and 0xFF
        val side = pixels[4 * w + 5] and 0xFF
        assertTrue("centre $centre side $side", centre in 1..254 && side == centre)
    }

    @Test
    fun theEdgeKeepsItsColourWhenWhiteReadsOnIt() {
        // Apple's blue under «Superestrella» stays as it is.
        val blue = argb(21, 52, 100)
        assertEquals(blue, edgeColor(IntArray(8) { blue }))
    }

    @Test
    fun aLightEdgeIsDarkenedKeepingItsHue() {
        val c = edgeColor(IntArray(8) { argb(120, 180, 240) })
        val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
        assertTrue(b > g && g > r)
        val lum = androidx.compose.ui.graphics.Color(c).luminance()
        assertTrue(1.05f / (lum + 0.05f) >= 4.5f)
    }

    @Test
    fun underAVerticalCoverEachSideKeepsItsColourThenBlendsIntoOne() {
        // «Al golpito»: blue on the left of the bottom edge, orange on the right.
        val w = 24
        val pixels = IntArray(w * 2) { i -> if (i % w < w / 2) argb(15, 62, 124) else argb(125, 95, 66) }
        val strip = edgeStrip(pixels, w, 2)
        fun blue(p: Int) = p and 0xFF
        fun red(p: Int) = (p shr 16) and 0xFF
        val left = strip[0]
        val right = strip[STRIP_COLUMNS - 1]
        assertTrue(blue(left) > red(left))
        assertTrue(red(right) > blue(right))
        // The last row is one colour: the edge's own.
        val last = (0 until STRIP_COLUMNS).map { strip[(STRIP_ROWS - 1) * STRIP_COLUMNS + it] }.toSet()
        assertEquals(setOf(edgeColor(pixels)), last)
    }

    /** «30» (Rubén, 16-oct): teal background, hair and face reaching the bottom edge. */
    private fun thirty(w: Int, h: Int) = IntArray(w * h) { i ->
        val x = i % w; val y = i / w
        when {
            y > h / 2 && x < w / 2 -> argb(205, 175, 120) // hair
            y > h / 2 && x >= w / 2 && x < w - 2 -> argb(200, 150, 130) // face
            else -> argb(28, 65, 75) // background
        }
    }

    @Test
    fun theBackgroundIsWhatSurroundsThePicture() {
        val w = 40; val h = 60
        val c = backgroundColor(thirty(w, h), w, h)!!
        assertEquals(argb(28, 65, 75), c)
    }

    @Test
    fun underAVerticalCoverTheBackgroundGoesOnNotTheFace() {
        val w = 40; val h = 60
        val pixels = thirty(w, h)
        val bottom = pixels.copyOfRange(w * (h - 2), w * h)
        val bg = backgroundColor(pixels, w, h)
        val strip = edgeStrip(bottom, w, 2, bg)
        // Right under the hair and the face: the background, not their colours.
        for (c in 0 until STRIP_COLUMNS) {
            val p = strip[c]
            assertTrue("column $c", (p and 0xFF) > ((p shr 16) and 0xFF))
        }
        val last = (0 until STRIP_COLUMNS).map { strip[(STRIP_ROWS - 1) * STRIP_COLUMNS + it] }.toSet()
        assertEquals(setOf(bg), last)
    }

    @Test
    fun aPictureWithNoBackgroundOfItsOwnKeepsItsEdge() {
        // Every pixel of the sides a different colour: no background, the edge goes on as before.
        val w = 20; val h = 20
        val pixels = IntArray(w * h) { i -> argb((i * 37) % 256, (i * 91) % 256, (i * 53) % 256) }
        assertNull(backgroundColor(pixels, w, h))
    }
}
