package com.rubengb.kalena.watch

import org.junit.Assert.assertTrue
import org.junit.Test

class ClockColorTest {
    private fun cover(top: Int, rest: Int, size: Int = 32) = IntArray(size * size) { i -> if (i / size < size / 4) top else rest }

    private fun contrastBehind(color: Int, behind: Int) = ClockColor.contrast(ClockColor.luminance(color), ClockColor.luminance(behind))

    @Test
    fun takesTheCoversColourInALightTone() {
        // A teal sky over a dark field: a light teal.
        val teal = 0xFF2A6F78.toInt()
        val (color, lighter) = ClockColor.of(cover(teal, 0xFF1A1A1A.toInt()), 32, 32)
        val b = color and 0xFF
        val r = (color shr 16) and 0xFF
        assertTrue(lighter)
        assertTrue("bluish green, not grey: r=$r b=$b", b > r)
        assertTrue(contrastBehind(color, teal) >= ClockColor.MIN_CONTRAST)
    }

    @Test
    fun neverHidesOnALightCover() {
        val yellow = 0xFFF2E6A0.toInt()
        val (color, lighter) = ClockColor.of(cover(yellow, yellow), 32, 32)
        assertTrue(!lighter)
        assertTrue(contrastBehind(color, yellow) >= ClockColor.MIN_CONTRAST)
    }

    @Test
    fun readsOnAGreyCover() {
        val grey = 0xFF808080.toInt()
        val (color, _) = ClockColor.of(cover(grey, grey), 32, 32)
        assertTrue(contrastBehind(color, grey) >= ClockColor.MIN_CONTRAST)
    }
}
