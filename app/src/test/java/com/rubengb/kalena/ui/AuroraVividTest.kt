package com.rubengb.kalena.ui

import com.rubengb.kalena.ui.theme.auroraVivid
import com.rubengb.kalena.ui.theme.hsvOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Galaxy's aurora (Jorge, 30-dic): the two most vivid colours of a cover, even when they are a small part of it. */
class AuroraVividTest {
    private val grey = 0xFF8A8580.toInt()
    private val beige = 0xFFB8A890.toInt()
    private val red = 0xFFD02020.toInt()
    private val pink = 0xFFE83A8C.toInt()
    private val blue = 0xFF2040C0.toInt()

    @Test
    fun aGreyCoverHasNoVividColours() {
        assertTrue(auroraVivid(listOf(grey to 900, beige to 600)).isEmpty())
        assertTrue(auroraVivid(emptyList()).isEmpty())
    }

    @Test
    fun aSmallRedOnAGreyWallStillComesOut() {
        // Sia's «This Is Acting»: grey wall, the red circle a small part of it.
        val vivid = auroraVivid(listOf(grey to 2000, beige to 800, red to 60))
        assertEquals(1, vivid.size)
        assertEquals(0f, hsvOf(vivid[0])[0], 3f)
    }

    @Test
    fun theTwoStrongestHuesInOrder() {
        val vivid = auroraVivid(listOf(blue to 300, pink to 500, red to 40, grey to 900))
        assertEquals(2, vivid.size)
        assertEquals(hsvOf(pink)[0], hsvOf(vivid[0])[0], 3f)
        assertEquals(hsvOf(blue)[0], hsvOf(vivid[1])[0], 3f)
    }
}
