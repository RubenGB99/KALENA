package com.rubengb.kalena.ui

import com.rubengb.kalena.data.artwork.TallCovers
import com.rubengb.kalena.ui.player.glowColorsOf
import com.rubengb.kalena.ui.player.hslOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlowColorsTest {

    @Test
    fun mostPresentColoursWithoutBlackOrWhite() {
        val black = 0xFF050505.toInt()
        val blue = 0xFF2E6AA7.toInt()
        val purple = 0xFF904588.toInt()
        val teal = 0xFF2D9DA8.toInt()
        val white = 0xFFFAFAFA.toInt()
        val glows = glowColorsOf(listOf(black to 900, white to 800, blue to 500, purple to 300, teal to 200))
        listOf(blue, purple, teal).zip(glows).forEach { (want, got) -> assertEquals(hslOf(want)[0], hslOf(got)[0], 2f) }
    }

    @Test
    fun alikeColoursCountOnceAndFewerAreReused() {
        val red = 0xFFB03A2A.toInt()
        val alsoRed = 0xFFB4402E.toInt()
        val glows = glowColorsOf(listOf(red to 500, alsoRed to 400))
        assertEquals(3, glows.size)
        assertTrue(glows.all { kotlin.math.abs(hslOf(it)[0] - hslOf(red)[0]) < 3f })
    }

    @Test
    fun lightnessIsMedium() {
        val darkBlue = 0xFF0A1A3A.toInt()
        glowColorsOf(listOf(darkBlue to 1)).forEach { assertTrue(hslOf(it)[2] in 0.33f..0.62f) }
    }

    @Test
    fun onlyTallCountsAsVertical() {
        assertTrue(TallCovers.isTall(720, 960))
        assertTrue(TallCovers.isTall(1080, 1920))
        assertFalse(TallCovers.isTall(1000, 1000))
        assertFalse(TallCovers.isTall(1920, 1080))
        assertFalse(TallCovers.isTall(0, 100))
    }
}
