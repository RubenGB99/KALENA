package com.rubengb.kalena.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueueOrderTest {
    // Shuffled: the list's songs 0…4 play as 3, 0, 4, 1, 2.
    private val shuffled = listOf(3, 0, 4, 1, 2)

    @Test
    fun aSongMovesDownInTheShuffledOrder() {
        // Song 0 (second to play) dragged to where song 1 is (fourth).
        assertEquals(listOf(3, 4, 1, 0, 2), moveInOrder(shuffled, from = 0, to = 1))
    }

    @Test
    fun aSongMovesUpInTheShuffledOrder() {
        assertEquals(listOf(3, 2, 0, 4, 1), moveInOrder(shuffled, from = 2, to = 0))
    }

    @Test
    fun nothingToMove() {
        assertNull(moveInOrder(shuffled, 1, 1))
        assertNull(moveInOrder(shuffled, 7, 1))
    }
}
