package com.rubengb.kalena.watch

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The ring of Inmersivo in the cover's colour (Rubén, 23-oct), always visible on the dark cover. */
class CoverRingTest {
    @Test
    fun aDarkCoverGivesABrightRingOfItsColour() {
        val ring = coverRing(Color(0xFF401010).toArgb())
        assertTrue(ring.red > 0.9f)
        assertTrue(ring.red > ring.green * 2 && ring.red > ring.blue * 2)
    }

    @Test
    fun aGreyCoverGivesALightGreyAndNoneKalenasColour() {
        assertEquals(Color(0xFFDDDDDD), coverRing(Color(0xFF555555).toArgb()))
        assertEquals(WatchColors.Accent, coverRing(null))
    }
}
