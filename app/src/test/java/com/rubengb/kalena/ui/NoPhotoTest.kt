package com.rubengb.kalena.ui

import com.rubengb.kalena.ui.components.isGreyFigure
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoPhotoTest {
    private fun argb(a: Int, r: Int, g: Int, b: Int) = (a shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun aGreySilhouetteIsNoPhoto() {
        val pixels = List(100) { if (it % 3 == 0) argb(255, 150, 150, 152) else argb(0, 0, 0, 0) }
        assertTrue(isGreyFigure(pixels))
    }

    @Test
    fun aCutOutPhotoInColourIsShown() {
        // Skin, hair and clothes on a transparent background.
        val colours = listOf(argb(255, 224, 172, 140), argb(255, 90, 50, 30), argb(255, 200, 30, 60))
        val pixels = List(100) { if (it % 2 == 0) colours[it % 3] else argb(0, 0, 0, 0) }
        assertFalse(isGreyFigure(pixels))
    }
}
