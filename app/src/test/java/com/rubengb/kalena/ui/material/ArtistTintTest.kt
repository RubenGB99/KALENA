package com.rubengb.kalena.ui.material

import com.materialkolor.hct.Hct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistTintTest {
    private fun picture(top: Int, foot: Int, w: Int = 16, h: Int = 20) = IntArray(w * h) { i -> if (i / w >= h - 3) foot else top }

    @Test fun pageTakesTheFootsColourDarkEnough() {
        val (bg, name) = ArtistTint.of(picture(0xFFE0C040.toInt(), 0xFF6A3FA0.toInt()), 16, 20, dark = true)
        val b = Hct.fromInt(bg); val f = Hct.fromInt(0xFF6A3FA0.toInt())
        assertTrue("hue ${b.hue} vs ${f.hue}", kotlin.math.abs(b.hue - f.hue) < 12)
        assertTrue(b.tone in 11.0..31.0)
        assertTrue(Hct.fromInt(name).tone > 80)
    }

    @Test fun whiteFootStillDark() {
        val (bg, _) = ArtistTint.of(picture(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 16, 20, dark = true)
        assertTrue(Hct.fromInt(bg).tone <= 31.0)
    }

    @Test fun greyPhotoGreyName() {
        val (_, name) = ArtistTint.of(picture(0xFF808080.toInt(), 0xFF303030.toInt()), 16, 20, dark = true)
        assertTrue("chroma ${Hct.fromInt(name).chroma}", Hct.fromInt(name).chroma < 10)
    }

    @Test fun lightTheme() {
        val (bg, name) = ArtistTint.of(picture(0xFF102030.toInt(), 0xFF101010.toInt()), 16, 20, dark = false)
        assertTrue(Hct.fromInt(bg).tone >= 84.0)
        assertEquals(30.0, Hct.fromInt(name).tone, 2.0)
    }
}
