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
    fun theFrameAverageSkipsWhatWasNotDrawn() {
        val blue = (0xFF shl 24) or (21 shl 16) or (52 shl 8) or 100
        val navy = (0xFF shl 24) or (13 shl 16) or (22 shl 8) or 38
        val avg = com.rubengb.kalena.ui.theme.averageOpaque(intArrayOf(blue, navy, 0, 0))!!
        assertEquals(Color(17, 37, 69), avg)
        assertEquals(null, com.rubengb.kalena.ui.theme.averageOpaque(intArrayOf(0, 0)))
    }
}
