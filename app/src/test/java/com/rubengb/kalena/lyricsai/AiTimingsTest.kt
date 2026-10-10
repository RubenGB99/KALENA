package com.rubengb.kalena.lyricsai

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiTimingsTest {
    private var clock = 0L
    private fun watch() = AiStopwatch { clock }

    @Test
    fun eachPartRunsFromItsStageToTheNextOne() {
        val w = watch()
        clock = 1_000; w.startAlignment()
        clock = 1_000; w.stage(AiStage.SEPARATING_LEAD)
        clock = 5_000; w.stage(AiStage.SEPARATING_LEAD) // repeated progress of the same stage
        clock = 11_000; w.stage(AiStage.ALIGNING)
        clock = 12_000; w.stage(AiStage.ALIGNING)
        clock = 14_000; w.stage(AiStage.SEPARATING_VOCALS)
        clock = 20_000; w.stage(AiStage.FINISHING)
        assertArrayEquals(longArrayOf(10_000, 3_000, 6_000, 500), w.parts(end = 20_500))
        assertFalse(w.cached)
    }

    @Test
    fun withTheSeparationFromTheCacheThereIsNoSeparationTime() {
        val w = watch()
        clock = 0; w.startAlignment()
        clock = 200; w.stage(AiStage.ALIGNING)
        clock = 3_000; w.stage(AiStage.FINISHING)
        assertArrayEquals(longArrayOf(0, 3_000, 0, 100), w.parts(end = 3_100))
        assertTrue(w.cached)
    }

    @Test
    fun restingIsAddedUpWhileThePhoneCoolsDown() {
        val w = watch()
        clock = 1_000; w.resting("enfriando")
        clock = 2_000; w.resting("enfriando")
        clock = 4_000; w.resting(null)
        clock = 9_000; w.resting("bateria")
        clock = 9_500; w.resting(null)
        assertEquals(3_500L, w.restingMs)
        assertEquals("1:02:05", AiTimings.clock(3_725_000))
        assertEquals("3:07", AiTimings.clock(187_400))
    }
}
