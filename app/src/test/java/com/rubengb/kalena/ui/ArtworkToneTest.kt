package com.rubengb.kalena.ui

import com.rubengb.kalena.ui.theme.pickTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArtworkToneTest {
    private val grey = 0xFF808080.toInt()
    private val black = 0xFF101010.toInt()
    private val red = 0xFFD02020.toInt()
    private val blue = 0xFF2040C0.toInt()

    @Test
    fun aColourThatFillsAGoodPartWinsOverAGreyBackground() {
        assertEquals(red, pickTone(listOf(grey to 500, red to 300)))
    }

    @Test
    fun aTinyTouchOfColourDoesNotPaintThePage() {
        assertEquals(black, pickTone(listOf(black to 900, red to 40)))
    }

    @Test
    fun theMorePlentifulOfTwoColoursWins() {
        assertEquals(blue, pickTone(listOf(red to 200, blue to 400)))
    }

    @Test
    fun aGreyPictureStaysGreyAndNothingGivesNothing() {
        assertEquals(grey, pickTone(listOf(grey to 600, black to 300)))
        assertNull(pickTone(emptyList()))
    }
}
