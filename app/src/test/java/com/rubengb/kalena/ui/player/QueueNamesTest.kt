package com.rubengb.kalena.ui.player

import com.rubengb.kalena.player.endOfYours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** The queue's rows keep their name wherever they go (3.16.5). */
class QueueNamesTest {
    @Test fun aMoveKeepsEveryName() {
        val n = QueueNames(); val a = n.of(listOf("x", "y", "z", "w"))
        assertEquals(listOf(a[0], a[2], a[3], a[1]), n.of(listOf("x", "z", "w", "y")))
    }
    @Test fun theSameSongTwice() {
        val n = QueueNames(); val a = n.of(listOf("x", "y", "x")); assertNotEquals(a[0], a[2])
        assertEquals(listOf(a[1], a[2]), n.of(listOf("y", "x")))
    }
    @Test fun theSameSongTwiceMovedByHand() {
        val n = QueueNames(); val a = n.of(listOf("x", "y", "x", "z"))
        val shown = listOf(a[2] to "x", a[0] to "x", a[1] to "y", a[3] to "z")
        assertEquals(shown.map { it.first }, n.of(shown.map { it.second }, shown))
    }
    @Test fun newOnesGetNewNames() {
        val n = QueueNames(); val a = n.of(listOf("x", "y")); val b = n.of(listOf("x", "k", "y", "x"))
        assertEquals(a, listOf(b[0], b[2])); assertEquals(4, b.toSet().size)
    }
    @Test fun addedSongsGoBeforeKalenas() {
        assertEquals(3, endOfYours(listOf(false, false, false, true, true), 0))
        assertEquals("one of Kalena's sounding", 5, endOfYours(listOf(false, false, true, true, true, true), 4))
        assertEquals(2, endOfYours(listOf(false, false), 1))
    }
}
