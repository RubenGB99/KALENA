package com.rubengb.kalena.ui

import com.rubengb.kalena.ui.player.CREST_OF_BAR
import com.rubengb.kalena.ui.theme.barTones
import com.rubengb.kalena.ui.theme.hsvOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Galaxy's progress bar (Jorge's note of 20-oct, G2): vivid colours from the cover, low waves. */
class BarTonesTest {
    private val red = 0xFFD02030.toInt()
    private val blue = 0xFF2040C0.toInt()
    private val green = 0xFF30A050.toInt()
    private val grey = 0xFF808080.toInt()
    private val dullBrown = 0xFF6A5A50.toInt()

    @Test
    fun fourTonesAllVivid() {
        val tones = barTones(listOf(red to 500, blue to 300, green to 200), red)
        assertEquals(4, tones.size)
        tones.forEach { val c = hsvOf(it); assertTrue(c[1] >= 0.55f && c[2] >= 0.85f) }
    }

    @Test
    fun theBarTakesTheCoversColourAndTheWavesItsOthers() {
        val tones = barTones(listOf(red to 500, blue to 300, green to 200), red)
        assertTrue(hsvOf(tones[0])[0] in 345f..360f || hsvOf(tones[0])[0] < 10f)
        val hues = tones.drop(1).map { hsvOf(it)[0] }
        assertTrue(hues.any { it in 210f..240f })
        assertTrue(hues.any { it in 120f..150f })
    }

    @Test
    fun aWashedOutVibrantGivesWayToTheMostColourful() {
        val tones = barTones(listOf(grey to 800, dullBrown to 100, blue to 50), grey)
        assertTrue(hsvOf(tones[0])[0] in 210f..240f)
    }

    @Test
    fun aGreyCoverGivesWhitesNotAWashedGrey() {
        val tones = barTones(listOf(grey to 800), grey)
        assertEquals(4, tones.size)
        tones.forEach { assertTrue(hsvOf(it)[2] >= 0.84f) }
    }

    @Test
    fun crestsStayLow() {
        // Jorge's review of 2.46.0, point 11: One UI's media card, about 1.3 times the bar.
        assertTrue(CREST_OF_BAR in 1.2f..1.5f)
    }

    @Test
    fun theBarTakesTheMostVividAndDominantColourNotAndroidsVibrant() {
        // 22-oct, G7: a magenta cover with a little blue violet, Android's «vibrant» being the violet.
        val magenta = 0xFFD0209A.toInt()
        val violet = 0xFF5A3AD0.toInt()
        val tones = barTones(listOf(magenta to 600, violet to 120, grey to 300), violet)
        assertTrue(hsvOf(tones[0])[0] in 300f..340f)
    }
}
