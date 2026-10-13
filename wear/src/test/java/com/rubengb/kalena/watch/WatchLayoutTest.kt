package com.rubengb.kalena.watch

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchLayoutTest {
    @Test
    fun textNearTheBottomKeepsInsideTheRoundScreen() {
        // A 192 dp watch, the artist's line about 19 dp above the bottom: the circle is only
        // about 120 dp wide there, so the text keeps more than 30 dp in from each side.
        val inset = sideInset(192.dp, 19.dp)
        assertTrue("inset $inset", inset.value in 30f..42f)
        // Higher up the circle is wider: less inset.
        assertTrue(sideInset(192.dp, 60.dp) < inset)
        // Never less than the usual margin.
        assertTrue(sideInset(192.dp, 96.dp) >= 16.dp)
    }

    @Test
    fun clockReadsMinutesAndSeconds() {
        assertEquals("1:23", clock(83_000))
        assertEquals("0:05", clock(5_400))
        assertEquals("3:45", clock(225_000))
        assertEquals("0:00", clock(-10))
    }

    @Test
    fun listItemsNarrowNearTheRoundEdge() {
        // A 450 px round screen, an item 400 px wide.
        val middle = roundFitScale(top = 200f, bottom = 250f, width = 400f, screenWidth = 450f, screenHeight = 450f, margin = 10f)
        assertEquals(1f, middle, 0.001f)
        val nearTop = roundFitScale(top = 30f, bottom = 80f, width = 400f, screenWidth = 450f, screenHeight = 450f, margin = 10f)
        assertTrue("near the top $nearTop", nearTop < 0.8f)
        // Even further out it is narrower still, but never below the floor.
        val edge = roundFitScale(top = 0f, bottom = 20f, width = 400f, screenWidth = 450f, screenHeight = 450f, margin = 10f)
        assertTrue(edge <= nearTop && edge >= 0.55f)
    }
}
