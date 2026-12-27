package com.rubengb.kalena.watch

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class WatchLookTest {
    private fun contrast(a: Color, b: Color): Float { val (x, y) = listOf(a.luminance(), b.luminance()).sortedDescending(); return (x + 0.05f) / (y + 0.05f) }

    @Test fun everyCoverReads() {
        val covers = listOf(0xFFE0603A, 0xFF2E9BD0, 0xFFFFE000, 0xFF00FF40, 0xFF0000FF, 0xFFFF00AA, 0xFFFFFFFF, 0xFF000000, 0xFF8A8A8A, 0xFF101018, 0xFFF5F0E0)
        for (c in covers) for (a in listOf(null, 0xFF203040.toInt(), 0xFFFFB59C.toInt())) {
            val t = tonesOf(c.toInt(), a)
            assertTrue("white on the ground of ${c.toString(16)}: ${contrast(Color.White, t.ground)}", contrast(Color.White, t.ground) >= 7f)
            assertTrue("ink on the tone of ${c.toString(16)} $a: ${contrast(t.ink, t.tone)}", contrast(t.ink, t.tone) >= 4.5f)
            assertTrue("tone on black", contrast(t.tone, Color.Black) >= 7f)
        }
    }

    @Test fun greyCoversStayGrey() = tonesOf(0xFF8A8A8A.toInt(), null).let { t -> listOf(t.ground, t.deep, t.tone, t.ink).forEach { assertEquals(it.red, it.blue, 0.01f) } }

    /** Whatever its place, the four corners inside the round face, and never away from the middle. */
    @Test fun itemsFitInside() {
        val s = 480f
        for (h in listOf(100f, 238f)) for (top in -60..460 step 10) {
            val w = 430f
            val f = roundFitTowardsCentre(top.toFloat(), top + h, w, s, s, 8f)
            if (f.scale <= 0.56f) continue
            val at = top + h * f.pivot
            for (y in listOf(at - h * f.pivot * f.scale, at + h * (1 - f.pivot) * f.scale)) assertTrue("$top", hypot(w * f.scale / 2, y - s / 2) <= s / 2)
        }
        assertEquals(1f, roundFitTowardsCentre(200f, 280f, 430f, s, s, 8f).scale, 0f)
    }
}
