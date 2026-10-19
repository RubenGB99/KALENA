package com.rubengb.kalena.watch

import org.junit.Assert.assertEquals
import org.junit.Test

/** Jorge's note of 16-oct, point 13: the watch's time follows the phone's, without guessing. */
class WatchTimeTest {
    @Test
    fun countsOnFromWhenThePhoneReadIt() {
        // Read at 1 000 (phone clock), arrived at 1 300: at 5 000 it is 4 s later, not 3,7.
        assertEquals(64_000L, shownPosition(60_000, 1_000, 1_300, playing = true, now = 5_000))
    }

    @Test
    fun pausedStaysWhereItIs() {
        assertEquals(60_000L, shownPosition(60_000, 1_000, 1_300, playing = false, now = 90_000))
    }

    @Test
    fun clocksFarApartUseTheArrival() {
        assertEquals(63_000L, shownPosition(60_000, 500_000, 2_000, playing = true, now = 5_000))
    }

    @Test
    fun withoutNewsItStopsCounting() {
        // Nothing for minutes: it stops 45 s after the last news, not counting blind.
        assertEquals(60_000L + 45_000L, shownPosition(60_000, 1_000, 1_000, playing = true, now = 600_000))
    }
}
