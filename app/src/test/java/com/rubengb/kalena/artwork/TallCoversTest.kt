package com.rubengb.kalena.artwork

import com.rubengb.kalena.data.artwork.TallCovers
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TallCoversTest {

    @Test
    fun onlyTallCountsAsVertical() {
        assertTrue(TallCovers.isTall(720, 960))
        assertTrue(TallCovers.isTall(1080, 1920))
        assertFalse(TallCovers.isTall(1000, 1000))
        assertFalse(TallCovers.isTall(1920, 1080))
        assertFalse(TallCovers.isTall(0, 100))
    }
}
