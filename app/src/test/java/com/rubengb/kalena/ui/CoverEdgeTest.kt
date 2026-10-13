package com.rubengb.kalena.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.rubengb.kalena.ui.theme.readableUnderWhite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The colour under the full-screen cover keeps its hue and stays dark enough for white text. */
class CoverEdgeTest {
    @Test
    fun appleLikeEdgesStayAsTheyAre() {
        // Colours measured under Apple Music's covers (Rubén's recordings of 13-oct).
        for (c in listOf(Color(21, 52, 100), Color(9, 11, 8), Color(9, 56, 61), Color(167, 53, 95))) {
            assertEquals(c, readableUnderWhite(c))
        }
    }

    @Test
    fun aWhiteEdgeIsDarkenedForTheText() {
        val c = readableUnderWhite(Color.White)
        assertTrue(c.luminance() <= 0.3f)
        assertTrue(c.luminance() > 0.1f)
    }

    @Test
    fun aThinStripeOfAnotherColourDoesNotMuddyTheEdge() {
        // El Baifo's lower edge: blue sea, green reeds and a thinner red reed.
        fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        val blue = argb(16, 80, 160)
        val green = argb(112, 152, 112)
        val red = argb(232, 16, 32)
        val pixels = IntArray(4) { blue } + IntArray(3) { green } + IntArray(2) { red } + intArrayOf(0)
        assertEquals(Color(57, 110, 139), com.rubengb.kalena.ui.theme.dominantMix(pixels))
        assertEquals(null, com.rubengb.kalena.ui.theme.dominantMix(intArrayOf(0, 0)))
    }
}
