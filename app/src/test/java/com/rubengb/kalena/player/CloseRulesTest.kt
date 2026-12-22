package com.rubengb.kalena.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rubén, 22-dic: closing Kalena stops the music; only with Android Auto connected does it go on. */
class CloseRulesTest {
    @Test fun closingStopsTheMusic() {
        assertFalse(CloseRules.keepPlaying(carConnected = false, playing = true))
        assertFalse(CloseRules.keepPlaying(carConnected = false, playing = false))
    }

    @Test fun withAndroidAutoItGoesOn() {
        assertTrue(CloseRules.keepPlaying(carConnected = true, playing = true))
        assertFalse(CloseRules.keepPlaying(carConnected = true, playing = false))
    }
}
