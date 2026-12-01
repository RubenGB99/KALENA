package com.rubengb.kalena.connect

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 3.6.10 (Jorge, 30-nov: the lyrics of the device followed ran ahead): Jellyfin moves the
 * position on by itself each second, so a report not seen arrive is never older than that second.
 */
class StalenessTest {
    @Test
    fun aReadPositionIsBehindByThePartOfTheSecondGone() {
        // Before 3.6.10 these were up to the time since the previous reading, and on the first
        // reading 7.4 s and 12 s: the position, already moved on by Jellyfin, was moved on again.
        assertEquals(400L, staleness(7_400L))
        assertEquals(0L, staleness(12_000L))
        assertEquals(999L, staleness(999L))
    }

    @Test
    fun anUnknownOrFutureCheckInAddsNothing() {
        assertEquals(0L, staleness(null))
        assertEquals(0L, staleness(-300L))
    }
}

/** The position of the device followed, anchored to its own reports (3.6.10). */
class SettleTest {
    private fun device(position: Long, checkIn: String?, paused: Boolean = false, song: String = "a", age: Long? = null) = ConnectDevice(
        sessionId = "s", deviceId = "d", name = "Tablet", client = "Kalena",
        nowPlayingId = song, nowPlayingTitle = null, nowPlayingArtist = null,
        durationMs = 300_000L, positionMs = position, isPaused = paused, queueIds = emptyList(), volume = null,
        readAtMs = 0L, reportedPositionMs = position, checkInAgeMs = age, checkIn = checkIn,
    )

    @Test
    fun aReportPushedIsOfThisMoment() {
        val before = settle(device(50_000L, "t1", age = 0L), null, 1_000L, pushed = true)
        val report = settle(device(60_000L, "t2", age = 2_300L), before, 11_000L, pushed = true)
        assertEquals(60_000L, report.positionMs)
        assertEquals(11_000L, report.readAtMs)
    }

    @Test
    fun jellyfinsOwnStepsAreLeftOut() {
        val report = settle(device(60_000L, "t2"), device(50_000L, "t1"), 11_000L, pushed = true)
        // Two seconds later Jellyfin has moved it on by itself to 62 s (and the push came late):
        // the device stays on its report, running on from it.
        val step = settle(device(62_000L, "t2", age = 2_900L), report, 13_900L, pushed = true)
        assertEquals(60_000L, step.positionMs)
        assertEquals(11_000L, step.readAtMs)
        assertEquals(62_900L, step.positionNow(13_900L))
    }

    @Test
    fun aReportNotSeenArriveIsBehindByThePartOfTheSecond() {
        // The first reading, 7.4 s after the report: Jellyfin has moved it on to 67 s.
        val first = settle(device(67_000L, "t2", age = 7_400L), null, 20_000L, pushed = true)
        assertEquals(67_400L, first.positionNow(20_000L))
        // Read (not pushed) after a new report.
        val read = settle(device(71_000L, "t3", age = 1_250L), first, 24_000L, pushed = false)
        assertEquals(71_250L, read.positionNow(24_000L))
    }

    @Test
    fun aPauseOrAnotherSongIsTakenAsItComes() {
        val playing = settle(device(60_000L, "t2"), device(50_000L, "t1"), 11_000L, pushed = true)
        val paused = settle(device(61_500L, "t3", paused = true), playing, 12_500L, pushed = true)
        assertEquals(61_500L, paused.positionNow(20_000L))
        val other = settle(device(0L, "t4", song = "b"), paused, 30_000L, pushed = true)
        assertEquals(500L, other.positionNow(30_500L))
    }
}
