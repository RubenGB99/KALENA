package com.rubengb.kalena.player

import com.rubengb.kalena.player.ConnectionWait.End
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.19.15: after a long cut the music comes back by itself, but never much later. */
class ConnectionWaitTest {
    private var clock = 0L
    private var said = 0

    private fun wait(backAt: Long, leftAt: Long = Long.MAX_VALUE, other: Boolean = false) = runBlocking {
        clock = 0; said = 0
        ConnectionWait.run(
            connected = { ms -> if (backAt <= clock + ms) { clock = maxOf(clock, backAt); true } else { clock += ms; false } },
            waiting = { clock < leftAt },
            other = { other },
            long = { said++ },
        )
    }

    @Test fun aShortCutSaysNothingMore() { assertEquals(End.BACK, wait(10_000)); assertEquals(0, said) }

    @Test fun aLongTunnelComesBack() { assertEquals(End.BACK, wait(6 * 60_000L)); assertEquals(1, said) }

    @Test fun tooLongIsGivenUp() {
        assertEquals(End.GIVEN_UP, wait(Long.MAX_VALUE))
        assertEquals(1, said)
        assertTrue(clock in 9 * 60_000L..10 * 60_000L)
    }

    @Test fun somethingElsePutOnIsLeftAlone() = assertEquals(End.LEFT, wait(Long.MAX_VALUE, leftAt = 200_000))

    @Test fun aSavedSongGoesOnInstead() = assertEquals(End.LEFT, wait(Long.MAX_VALUE, other = true))
}
