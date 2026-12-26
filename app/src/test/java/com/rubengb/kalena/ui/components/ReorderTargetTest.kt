package com.rubengb.kalena.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Moving rows by hand: a row is taken once the dragged one covers more than half of it, not at its edge. */
class ReorderTargetTest {
    private val rows = listOf(
        ReorderRow("a", 3, 0, 100),
        ReorderRow("b", 4, 100, 100),
        ReorderRow("c", 5, 200, 100),
    )

    @Test fun notBeforeTheMiddle() {
        assertNull(reorderTarget(rows, "a", 55f))
    }

    @Test fun pastTheMiddleDown() {
        assertEquals("b", reorderTarget(rows, "a", 65f))
    }

    @Test fun quickDragTakesTheFurthest() {
        assertEquals("c", reorderTarget(rows, "a", 170f))
    }

    @Test fun pastTheMiddleUp() {
        assertNull(reorderTarget(rows, "c", -55f))
        assertEquals("b", reorderTarget(rows, "c", -65f))
    }

    @Test fun aSmallTrembleAfterASwapDoesNotSwapBack() {
        // «a» has just taken b's place (now a at 100, b at 0; it is drawn at 65) and the finger trembles.
        val swapped = listOf(ReorderRow("b", 3, 0, 100), ReorderRow("a", 4, 100, 100), ReorderRow("c", 5, 200, 100))
        assertNull(reorderTarget(swapped, "a", -40f))
        assertNull(reorderTarget(swapped, "a", -30f))
    }
}
