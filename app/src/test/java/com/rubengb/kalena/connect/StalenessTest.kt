package com.rubengb.kalena.connect

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 3.6.10 (Jorge, 30-nov: the lyrics of the device followed ran ahead): Jellyfin moves the
 * position on by itself each second, so a position is never older than that second.
 */
class StalenessTest {
    @Test
    fun aPushedPositionIsOfThisMoment() {
        assertEquals(0L, staleness(7_400L, pushed = true))
        assertEquals(0L, staleness(null, pushed = true))
    }

    @Test
    fun aReadPositionIsBehindByThePartOfTheSecondGone() {
        // Before 3.6.10 these were 7.4 s and 12 s (capped): the position, already moved on by
        // Jellyfin, was moved on again.
        assertEquals(400L, staleness(7_400L, pushed = false))
        assertEquals(0L, staleness(12_000L, pushed = false))
        assertEquals(999L, staleness(999L, pushed = false))
    }

    @Test
    fun anUnknownOrFutureCheckInAddsNothing() {
        assertEquals(0L, staleness(null, pushed = false))
        assertEquals(0L, staleness(-300L, pushed = false))
    }
}
