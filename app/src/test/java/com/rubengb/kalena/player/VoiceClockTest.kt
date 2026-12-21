package com.rubengb.kalena.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Rubén, 10-nov, 18:29: the syllable fill «con tics». The player's place as the MediaController
 * gives it: real time plus an error that changes every 3 s (each new position from the session),
 * here between −40 and +40 ms, and once −165 ms as in Rubén's video of 18:33; 60 frames a second with some late frames.
 */
class VoiceClockTest {
    private val frames: List<Long> = buildList {
        var t = 1_000.0
        val r = java.util.Random(7)
        repeat(60 * 30) { add(t.toLong()); t += if (r.nextInt(20) == 0) 33.3 else 16.67 }
    }
    private fun reported(frame: Long): Long {
        val block = ((frame - 1_000) / 3_000).toInt()
        // Rubén's video of 18:33 («heart»): the fill went back 30 px at once, some 165 ms of song.
        val error = listOf(0, 35, -30, 40, -40, 10, -165, 30, -10, 20, 0)[block % 11]
        return 50_000 + (frame - 1_000) + error
    }

    private fun stats(places: List<Long>): Triple<Long, Double, Long> {
        val steps = places.zipWithNext { a, b -> b - a }
        val dts = frames.zipWithNext { a, b -> b - a }
        val backwards = steps.minOrNull()!!.coerceAtMost(0).let { -it }
        // Worst deviation of a frame's step from the frame's real time (the twitch).
        val worst = steps.zip(dts).maxOf { (s, d) -> abs(s - d).toDouble() }
        val truth = frames.map { 50_000 + (it - 1_000) }
        val far = places.zip(truth).maxOf { (p, t) -> abs(p - t) }
        return Triple(backwards, worst, far)
    }

    @Test fun theControllersPlaceJumps() {
        val (back, worst, _) = stats(frames.map(::reported))
        println("raw: back $back ms, worst step off by $worst ms")
        assertTrue(back > 100 && worst > 150)
    }

    @Test fun noJumpsNorGoingBack() {
        val clock = VoiceClock()
        val places = frames.map { clock.at(it, reported(it), playing = true) }
        val (back, worst, far) = stats(places)
        println("smoothed: back $back ms, worst step off by $worst ms, at most $far ms from the song's real place")
        assertEquals(0L, back)
        assertTrue("a frame never moves more than a quarter off real time (+1 ms of rounding): $worst", worst <= 33.3 * 0.25 + 1)
        // It follows the player: never further than the player's own error plus a little.
        assertTrue(far <= 175)
    }

    @Test fun seeksPausesAndNewSongsAreFollowedAtOnce() {
        val clock = VoiceClock()
        clock.at(0, 10_000, true); clock.at(16, 10_016, true)
        assertEquals(60_000L, clock.at(33, 60_000, true)) // seek forwards
        assertEquals(5_000L, clock.at(50, 5_000, true)) // seek backwards / new song
        assertEquals(5_200L, clock.at(66, 5_200, false)) // paused: what the player says
        assertEquals(5_200L, clock.at(66, 9_999, true)) // same frame: same place for every line
    }

    /** Jorge, 11-dic (the «e» of «house»): the player a little behind never takes the fill back. */
    @Test fun aLittleBehindIsWaitedOutNotShown() {
        val clock = VoiceClock()
        var t = 0L
        var shown = clock.at(t, 10_000, true)
        repeat(30) { t += 16; shown = maxOf(shown, clock.at(t, 10_000 + t, true)) }
        val before = clock.at(t, 10_000 + t, true)
        // A stall of 600 ms with the player reporting 400 ms behind where the words were.
        t += 600
        assertTrue(clock.at(t, before - 400, true) >= before)
        // A pause a little behind: no step back either.
        assertTrue(clock.at(t + 16, before - 100, false) >= before)
        // A real seek back still goes at once.
        assertEquals(1_000L, clock.at(t + 32, 1_000, true))
    }

    /** 3.8.15: a tap on the verse just before (a seek 800 ms back) is shown at once, not waited out. */
    @Test fun aSeekALittleBackIsShownAtOnce() {
        val clock = VoiceClock()
        var t = 0L
        repeat(30) { t += 16; clock.at(t, 20_000 + t, true) }
        val here = clock.at(t, 20_000 + t, true)
        // Without the seek being told: held (a small way back is the player lagging).
        assertTrue(clock.at(t + 16, here - 800, true) >= here)
        clock.jump()
        assertEquals(here - 800, clock.at(t + 32, here - 800, true))
        // The new place coming some frames after the seek (another device): still followed.
        var u = t + 48
        repeat(10) { u += 16; clock.at(u, here - 800 + (u - t - 32), true) }
        val now = clock.at(u + 16, here - 800 + (u + 16 - t - 32), true)
        clock.jump()
        clock.at(u + 32, now + 16, true) // the old place, the frame after the seek
        assertEquals(now - 1_000, clock.at(u + 48, now - 1_000, true)) // the new one, 3 frames later
        // The player settling 200 ms back after it: never shown going back.
        val settled = clock.at(u + 64, now - 1_000 + 16, true)
        assertTrue(clock.at(u + 80, settled - 200, true) >= settled)
        // Past the window, a small way back is waited out again (the player lagging).
        val later = clock.at(u + 1_200, now - 1_000 + 1_152, true)
        assertTrue(clock.at(u + 1_216, later - 800, true) >= later)
    }
}
