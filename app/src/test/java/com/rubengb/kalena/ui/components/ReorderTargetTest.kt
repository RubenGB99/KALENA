package com.rubengb.kalena.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Moving rows by hand: a row is taken once the dragged one passes its middle, not its edge. */
class ReorderTargetTest {
    private val rows = listOf(
        ReorderRow("a", 3, 0, 100),
        ReorderRow("b", 4, 100, 100),
        ReorderRow("c", 5, 200, 100),
    )

    @Test fun notBeforeTheMiddle() {
        // Its centre (50 + 60 = 110) is over «b», but not past b's middle (150).
        assertNull(reorderTarget(rows, "a", 60f))
    }

    @Test fun pastTheMiddleDown() {
        assertEquals("b", reorderTarget(rows, "a", 110f))
    }

    @Test fun quickDragTakesTheFurthest() {
        assertEquals("c", reorderTarget(rows, "a", 210f))
    }

    @Test fun pastTheMiddleUp() {
        assertNull(reorderTarget(rows, "c", -60f))
        assertEquals("b", reorderTarget(rows, "c", -110f))
    }

    @Test fun aSmallTrembleAfterASwapDoesNotSwapBack() {
        // «a» has just taken b's place (now a at 100, b at 0) and the finger moves back 5 px.
        val swapped = listOf(ReorderRow("b", 3, 0, 100), ReorderRow("a", 4, 100, 100), ReorderRow("c", 5, 200, 100))
        assertNull(reorderTarget(swapped, "a", -5f))
        assertNull(reorderTarget(swapped, "a", 5f))
    }
}
