package com.rubengb.kalena.ui

import com.rubengb.kalena.ui.player.CREST_OF_BAR
import com.rubengb.kalena.ui.theme.barTones
import com.rubengb.kalena.ui.theme.hsvOf
import com.rubengb.kalena.ui.theme.oklchOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Galaxy's progress bar (Jorge's note of 20-oct, G2; video of 2-nov): the cover's colours, light
 * and clear as One UI's, with crests about twice the bar.
 */
class BarTonesTest {
    private val red = 0xFFD02030.toInt()
    private val blue = 0xFF2040C0.toInt()
    private val green = 0xFF30A050.toInt()
    private val grey = 0xFF808080.toInt()
    private val dullBrown = 0xFF6A5A50.toInt()

    @Test
    fun fourTonesAllLightAndClear() {
        val tones = barTones(listOf(red to 500, blue to 300, green to 200), red)
        assertEquals(4, tones.size)
        tones.forEach { val (l, c, _) = oklchOf(it); assertTrue(l in 0.6f..0.8f && c >= 0.11f) }
    }

    @Test
    fun aDarkBlueCoverGivesOneUisSkyBlueNotAVioletOne() {
        // Jorge's video of 2-nov: One UI #2EA5FC where Kalena had #2259DF for the same cover.
        val bar = barTones(listOf(0xFF2259DF.toInt() to 500), 0xFF2259DF.toInt())[0]
        val hsv = hsvOf(bar)
        assertTrue(hsv[0] in 205f..230f)
        assertTrue(hsv[2] >= 0.95f)
        // One UI's own colour stays as it is.
        val oneUi = barTones(listOf(0xFF2EA5FC.toInt() to 500), 0xFF2EA5FC.toInt())[0]
        assertTrue(hsvOf(oneUi)[0] in 200f..210f)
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
    fun aVividRedStaysVividAsOneUis() {
        // Jorge's video of 4-nov: One UI's #E42D00 for «Cuando la noche arriba», where Kalena gave a
        // washed salmon (#E17D66); and the small red title wins over the big soft skin tone.
        val skin = 0xFFC8907A.toInt()
        val bar = barTones(listOf(skin to 900, 0xFFE42D00.toInt() to 60), skin)[0]
        val (l, c, h) = oklchOf(bar)
        assertTrue(c >= 0.19f)
        assertTrue(l <= 0.68f)
        assertTrue(h in 20f..45f)
    }

    @Test
    fun aGreyCoverGivesWhitesNotAWashedGrey() {
        val tones = barTones(listOf(grey to 800), grey)
        assertEquals(4, tones.size)
        tones.forEach { assertTrue(hsvOf(it)[2] >= 0.84f) }
    }

    @Test
    fun crestsAboutTwiceTheBar() {
        // Jorge's video of 2-nov: One UI's notification, crests about twice the bar.
        assertTrue(CREST_OF_BAR in 1.8f..2.2f)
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
