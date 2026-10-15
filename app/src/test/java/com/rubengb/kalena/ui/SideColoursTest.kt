package com.rubengb.kalena.ui

import com.rubengb.kalena.ui.artist.sideColours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SideColoursTest {
    @Test
    fun eachSideTakesItsOwnEdgeAboveThePerson() {
        val w = 20
        val h = 10
        val white = 0xFFF0F4F8.toInt()
        val blue = 0xFF2040C0.toInt()
        val dark = 0xFF101010.toInt()
        // Left edge white, right edge blue; the bottom rows (the person) dark everywhere.
        val pixels = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            when {
                y >= 8 -> dark
                x < w / 2 -> white
                else -> blue
            }
        }
        val (left, right) = sideColours(pixels, w, h)!!
        assertEquals(white, left)
        assertEquals(blue, right)
        assertNull(sideColours(IntArray(0), 0, 0))
    }
}
