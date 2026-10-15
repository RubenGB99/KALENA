package com.rubengb.kalena.ui

import com.rubengb.kalena.ui.theme.GalaxyNeutral
import com.rubengb.kalena.ui.theme.glowColours
import com.rubengb.kalena.ui.theme.hsvOf
import com.rubengb.kalena.ui.theme.rgbOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlowColoursTest {
    private val grey = 0xFF808080.toInt()
    private val black = 0xFF101010.toInt()
    private val red = 0xFFD02020.toInt()
    private val blue = 0xFF2040C0.toInt()
    private val green = 0xFF20B040.toInt()

    @Test
    fun aGreyPictureGivesTheSoftNeutral() {
        val neutral = GalaxyNeutral.map { (0xFF shl 24) or ((it.red * 255).toInt() shl 16) or ((it.green * 255).toInt() shl 8) or (it.blue * 255).toInt() }
        assertEquals(neutral, glowColours(listOf(grey to 600, black to 300)))
        assertEquals(neutral, glowColours(emptyList()))
    }

    @Test
    fun threeDifferentColoursOfThePictureInOrderOfPresence() {
        val glows = glowColours(listOf(blue to 500, red to 300, green to 200, grey to 900))
        assertEquals(3, glows.size)
        assertEquals(228f, hsvOf(glows[0])[0], 3f)
        assertEquals(0f, hsvOf(glows[1])[0], 3f)
        assertEquals(135f, hsvOf(glows[2])[0], 3f)
    }

    @Test
    fun twoShadesOfOneColourCountOnce() {
        val darkRed = 0xFFA01818.toInt()
        val glows = glowColours(listOf(red to 500, darkRed to 400, blue to 100))
        assertEquals(0f, hsvOf(glows[0])[0], 1f)
        assertEquals(228f, hsvOf(glows[1])[0], 3f)
    }

    @Test
    fun oneColourAloneMakesThreeGlowsOfIt() {
        val glows = glowColours(listOf(red to 800, grey to 900))
        assertEquals(3, glows.size)
        glows.forEach { assertEquals(0f, hsvOf(it)[0], 1f) }
    }

    @Test
    fun glowsAreNeverTooBrightNorTooSaturated() {
        val glows = glowColours(listOf(0xFFFF0000.toInt() to 500, 0xFF00FF00.toInt() to 400, 0xFF0000FF.toInt() to 300))
        glows.forEach {
            val (_, s, v) = hsvOf(it).let { c -> Triple(c[0], c[1], c[2]) }
            assertTrue(s <= 0.63f)
            assertTrue(v in 0.41f..0.73f)
        }
    }

    @Test
    fun hsvAndRgbGoBothWays() {
        listOf(red, blue, green, grey).forEach { assertEquals(it, hsvOf(it).let { c -> rgbOf(c[0], c[1], c[2]) }) }
    }
}
