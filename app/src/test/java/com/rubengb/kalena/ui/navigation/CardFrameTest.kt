package com.rubengb.kalena.ui.navigation

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The page opening out of its card (CardPage): where its box is and how it is scaled at each moment. */
class CardFrameTest {
    private val page = Size(1179f, 2556f)
    private val card = Rect(120f, 900f, 600f, 1380f)

    @Test
    fun startsAsTheCardAndEndsAsThePage() {
        val start = cardFrame(card, page, 0f)
        assertEquals(card, start.box)
        assertEquals(card.width / page.width, start.scale, 1e-4f)
        val end = cardFrame(card, page, 1f)
        assertEquals(Rect(0f, 0f, page.width, page.height), end.box)
        assertEquals(1f, end.scale, 1e-4f)
    }

    @Test
    fun growsWithoutGoingBackAndAlwaysCoversTheCard() {
        var last = cardFrame(card, page, 0f)
        for (i in 1..100) {
            val f = cardFrame(card, page, i / 100f)
            // Every edge moves outwards only, so the card under it is always covered (it never peeks out).
            assertTrue(f.box.left <= last.box.left && f.box.top <= last.box.top)
            assertTrue(f.box.right >= last.box.right && f.box.bottom >= last.box.bottom)
            assertTrue(f.box.left <= card.left && f.box.top <= card.top && f.box.right >= card.right && f.box.bottom >= card.bottom)
            // Upright, the page fits the box's width: its content keeps its proportions.
            assertEquals(f.box.width / page.width, f.scale, 1e-4f)
            last = f
        }
    }

    /** A tablet sideways (Rubén's videos of 27-oct): the page always covers the whole box, down to the card's bottom. */
    @Test
    fun sidewaysThePageCoversTheWholeBox() {
        val wide = Size(2880f, 1800f)
        val tile = Rect(120f, 900f, 600f, 1380f)
        for (i in 0..100) {
            val f = cardFrame(tile, wide, i / 100f)
            // The part of the page shown fills the box exactly, inside the page.
            assertEquals(f.box.width, f.window.width * f.scale, 0.5f)
            assertEquals(f.box.height, f.window.height * f.scale, 0.5f)
            assertTrue(f.window.left >= -0.01f && f.window.top >= -0.01f)
            assertTrue(f.window.right <= wide.width + 0.01f && f.window.bottom <= wide.height + 0.01f)
        }
        assertEquals(tile, cardFrame(tile, wide, 0f).box)
        assertEquals(Rect(0f, 0f, wide.width, wide.height), cardFrame(tile, wide, 1f).window)
    }
}
