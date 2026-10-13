package com.rubengb.kalena.ui

import androidx.compose.ui.graphics.Color
import com.rubengb.kalena.ui.artist.EdgeColours
import com.rubengb.kalena.ui.artist.belowRow
import com.rubengb.kalena.ui.artist.bottomColours
import com.rubengb.kalena.ui.artist.edgeColours
import org.junit.Assert.assertEquals
import org.junit.Test

class EdgeColoursTest {
    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun eachSideTakesItsOwnEdgeColour() {
        // 100 × 50: blue at the left edge, red at the right, green in the middle (never read).
        val w = 100
        val h = 50
        val pixels = IntArray(w * h) { i ->
            when (i % w) {
                in 0..2 -> rgb(0, 0, 255)
                in 97..99 -> rgb(255, 0, 0)
                else -> rgb(0, 255, 0)
            }
        }
        val edges = edgeColours(pixels, w, h)
        assertEquals(h, edges.left.size)
        assertEquals(1f, edges.left[10].blue, 0.01f)
        assertEquals(0f, edges.left[10].green, 0.01f)
        assertEquals(1f, edges.right[40].red, 0.01f)
        assertEquals(0f, edges.right[40].green, 0.01f)
    }

    @Test
    fun rowsAreSmoothedUpAndDown() {
        // Left edge black in the top half and white in the bottom half: around the middle the
        // side colour goes from one to the other gradually, not in a jump.
        val w = 100
        val h = 200
        val pixels = IntArray(w * h) { i -> if (i / w < 100) rgb(0, 0, 0) else rgb(255, 255, 255) }
        val left = edgeColours(pixels, w, h).left
        assertEquals(0f, left[50].red, 0.01f)
        assertEquals(1f, left[150].red, 0.01f)
        assertEquals(0.5f, left[100].red, 0.06f)
    }

    @Test
    fun belowTakesTheBottomEdgeColumnByColumn() {
        // 200 × 100: the bottom rows are red on the left half and blue on the right; above, green.
        val w = 200
        val h = 100
        val pixels = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            when {
                y < 97 -> rgb(0, 255, 0)
                x < 100 -> rgb(255, 0, 0)
                else -> rgb(0, 0, 255)
            }
        }
        val below = bottomColours(pixels, w, h)
        assertEquals(w, below.size)
        assertEquals(1f, below[20].red, 0.01f)
        assertEquals(0f, below[20].green, 0.01f)
        assertEquals(1f, below[180].blue, 0.01f)
        // Smoothed across the middle, no jump.
        assertEquals(0.5f, below[100].red, 0.06f)
    }

    @Test
    fun underThePictureTheColourChangesGraduallyNotInAStep() {
        // Sides white, the picture's bottom black: under the picture's edges the colour must go
        // from one to the other over several pieces, never jump.
        val edges = EdgeColours(List(10) { Color.White }, List(10) { Color.White }, List(50) { Color.Black })
        val row = belowRow(edges, x0 = 400f, w = 200f, width = 1000f, segments = 100)
        assertEquals(100, row.size)
        assertEquals(1f, row[5].red, 0.02f)
        // Softened widely: the middle stays clearly dark, with a little of the sides in it.
        assert(row[50].red < 0.15f) { "middle ${row[50].red}" }
        val biggestStep = row.zipWithNext { a, b -> kotlin.math.abs(a.red - b.red) }.maxOrNull()!!
        assert(biggestStep < 0.1f) { "step $biggestStep" }
    }
}
