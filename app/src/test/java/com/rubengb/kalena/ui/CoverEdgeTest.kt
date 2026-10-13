package com.rubengb.kalena.ui

import androidx.compose.ui.graphics.Color
import com.rubengb.kalena.ui.theme.ambientDim
import com.rubengb.kalena.ui.theme.boxBlur
import com.rubengb.kalena.ui.theme.contrastWithWhite
import com.rubengb.kalena.ui.theme.dominantMix
import com.rubengb.kalena.ui.theme.solidColour
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The solid colour under the full-screen cover and the tiny blur behind it (Jorge's spec of 13-oct). */
class CoverEdgeTest {
    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun aThinStripeOfAnotherColourDoesNotMuddyTheBottom() {
        // El Baifo's bottom: blue sea, green reeds and a thinner red reed.
        val pixels = IntArray(4) { argb(16, 80, 160) } + IntArray(3) { argb(112, 152, 112) } + IntArray(2) { argb(232, 16, 32) } + intArrayOf(0)
        assertEquals(Color(57, 110, 139), dominantMix(pixels))
        assertEquals(null, dominantMix(intArrayOf(0, 0)))
    }

    @Test
    fun theSolidColourAlwaysLetsSmallWhiteTextRead() {
        // White, pale yellow, bright pink, navy, near black: all end at 4.5:1 or more.
        for (c in listOf(Color.White, Color(250, 240, 180), Color(240, 90, 160), Color(20, 40, 110), Color(5, 5, 5))) {
            val solid = solidColour(c)
            assertTrue("$c -> $solid", contrastWithWhite(solid) >= 4.5f)
        }
    }

    @Test
    fun theSolidColourKeepsTheHue() {
        // A pink stays pink (red the strongest, then blue), a navy stays blue.
        val pink = solidColour(Color(240, 90, 160))
        assertTrue(pink.red > pink.blue && pink.blue > pink.green)
        val navy = solidColour(Color(20, 40, 110))
        assertTrue(navy.blue > navy.green && navy.green > navy.red)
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
    fun aLightAmbientIsDarkenedMoreThanADarkOne() {
        val solid = solidColour(Color(20, 40, 110))
        val light = IntArray(16) { argb(240, 240, 230) }
        val dark = IntArray(16) { argb(20, 30, 60) }
        assertTrue(ambientDim(light, 4, 4, solid) > ambientDim(dark, 4, 4, solid))
        assertTrue(ambientDim(light, 4, 4, solid) <= 0.75f && ambientDim(dark, 4, 4, solid) >= 0.15f)
    }
}
