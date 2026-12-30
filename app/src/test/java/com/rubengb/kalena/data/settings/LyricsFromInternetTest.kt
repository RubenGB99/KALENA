package com.rubengb.kalena.data.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** lrc.red only in Galaxy, where it is chosen (Rubén, 29-dic); going back to it finds the setting as it was. */
class LyricsFromInternetTest {
    @Test
    fun onlyInGalaxy() {
        val s = AppSettings(onlineLyrics = true)
        assertFalse(s.copy(playerStyle = PlayerStyle.IMMERSIVE).lyricsFromInternet)
        assertTrue(s.copy(playerStyle = PlayerStyle.GALAXY).lyricsFromInternet)
        assertFalse(s.copy(playerStyle = PlayerStyle.GALAXY, onlineLyrics = false).lyricsFromInternet)
    }
}
