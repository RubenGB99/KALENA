package com.rubengb.kalena.ui

import com.rubengb.kalena.ui.artist.addedLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The date on the artist's «last added» card, written as Apple Music does. */
class LatestSongCardTest {
    @Test
    fun jellyfinDatesReadAsAppleMusicWritesThem() {
        assertEquals("7 de ago. de 2026", addedLabel("2026-08-07T10:21:03.0000000Z"))
        assertEquals("13 de oct. de 2026", addedLabel("2026-10-13"))
        assertEquals("1 de sept. de 2025", addedLabel("2025-09-01T00:00:00Z"))
    }

    @Test
    fun noDateNoLabel() {
        assertNull(addedLabel(null))
        assertNull(addedLabel("ayer"))
    }
}
