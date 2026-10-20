package com.rubengb.kalena.watch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Jorge's note of 20-oct, G3: play / pause changes on touch, before the phone answers. */
class OptimisticPlayingTest {
    @Test
    fun touchShowsTheOppositeAtOnce() {
        val o = OptimisticPlaying()
        assertEquals(false, o.shown(playing = false))
        o.touch(playing = false)
        assertEquals(true, o.shown(playing = false))
    }

    @Test
    fun thePhoneWinsOnceItAnswers() {
        val o = OptimisticPlaying()
        o.touch(playing = true)
        assertEquals(false, o.shown(playing = true))
        o.settle()
        assertNull(o.touched)
        assertEquals(true, o.shown(playing = true))
    }

    @Test
    fun aSecondTouchGoesBack() {
        val o = OptimisticPlaying()
        o.touch(playing = false)
        o.touch(playing = false)
        assertEquals(false, o.shown(playing = false))
    }
}
