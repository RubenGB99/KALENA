package com.rubengb.kalena.ui.material

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The app's Material colours. Until 16-nov they were exactly the prototype's (reference values
 * from its Material Color Utilities 0.3.0, JS, kept below as the measure); the new Material has
 * more colour than them.
 */
class CoverSchemeTest {
    private val roles = listOf("primary", "onPrimary", "primaryContainer", "onPrimaryContainer", "secondaryContainer", "surface", "surfaceContainerHigh", "onSurfaceVariant", "outlineVariant")
    private val reference = mapOf(
        0xFFE91E63.toInt() to listOf(0xFFFFB2BE, 0xFF561D2A, 0xFF71333F, 0xFFFFD9DE, 0xFF5C3F43, 0xFF191112, 0xFF312829, 0xFFD6C2C3, 0xFF524345),
        0xFF3D7F7E.toInt() to listOf(0xFF80D5D3, 0xFF003736, 0xFF00504F, 0xFF9CF1EF, 0xFF324B4B, 0xFF0E1514, 0xFF252B2B, 0xFFBEC9C8, 0xFF3F4948),
        0xFF1A237E.toInt() to listOf(0xFFBDC2FF, 0xFF262B61, 0xFF3C4279, 0xFFE0E0FF, 0xFF444559, 0xFF131318, 0xFF29292F, 0xFFC7C5D0, 0xFF46464F),
        0xFFFFC107.toInt() to listOf(0xFFE9C16C, 0xFF3F2E00, 0xFF5B4300, 0xFFFFDF9E, 0xFF52452A, 0xFF17130B, 0xFF2E2921, 0xFFD0C5B4, 0xFF4D4639),
        0xFF7B2FF7.toInt() to listOf(0xFFD2BCFD, 0xFF38265C, 0xFF4F3D74, 0xFFEADDFF, 0xFF4A4358, 0xFF141218, 0xFF2B292F, 0xFFCBC4CF, 0xFF49454E),
    )
    private val mono = listOf(0xFFFFFFFF, 0xFF1B1B1B, 0xFFD4D4D4, 0xFF000000, 0xFF474747, 0xFF131313, 0xFF2A2A2A, 0xFFC6C6C6, 0xFF474747)

    private fun rolesOf(seed: Int?): List<Long> {
        val c = CoverScheme.colorScheme(seed)
        return listOf(c.primary, c.onPrimary, c.primaryContainer, c.onPrimaryContainer, c.secondaryContainer, c.surface, c.surfaceContainerHigh, c.onSurfaceVariant, c.outlineVariant)
            .map { it.toArgb().toLong() and 0xFFFFFFFFL }
    }

    /**
     * The new Material (Rubén, 16-nov: «con más color»): for every seed the accents and the
     * surfaces carry more of the cover's colour than the prototype's scheme did, and text still
     * reads on them (the prototype's values above stay as the measure).
     */
    @Test fun moreColourThanThePrototype() {
        fun chroma(argb: Long) = com.materialkolor.hct.Hct.fromInt(argb.toInt()).chroma
        fun tone(argb: Long) = com.materialkolor.hct.Hct.fromInt(argb.toInt()).tone
        reference.forEach { (seed, old) ->
            val got = rolesOf(seed)
            val primary = roles.indexOf("primary"); val surface = roles.indexOf("surface"); val container = roles.indexOf("primaryContainer")
            org.junit.Assert.assertTrue("seed ${Integer.toHexString(seed)}: primary less colourful", chroma(got[primary]) >= chroma(old[primary]) - 0.5)
            // 3.9.0 (Rubén, 21-dic: «me cansa tanto color por todos lados»): the surfaces are calm greys.
            org.junit.Assert.assertTrue("seed ${Integer.toHexString(seed)}: surface not a calm grey", chroma(got[surface]) < 4.0)
            org.junit.Assert.assertTrue("seed ${Integer.toHexString(seed)}: container less colourful", chroma(got[container]) >= chroma(old[container]) - 0.5)
            // Text on the accents reads (WCAG's 4.5 : 1 for text).
            val c = CoverScheme.colorScheme(seed)
            fun ratio(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Double {
                val la = a.luminance() + 0.05; val lb = b.luminance() + 0.05
                return maxOf(la, lb) / minOf(la, lb).toDouble()
            }
            org.junit.Assert.assertTrue("seed ${Integer.toHexString(seed)}: onPrimary on primary", ratio(c.onPrimary, c.primary) >= 4.5)
            org.junit.Assert.assertTrue("seed ${Integer.toHexString(seed)}: onPrimaryContainer on its container", ratio(c.onPrimaryContainer, c.primaryContainer) >= 4.5)
            org.junit.Assert.assertTrue("seed ${Integer.toHexString(seed)}: onSurface on surface", ratio(c.onSurface, c.surface) >= 4.5)
            // The watch and the widget keep the prototype's scheme exactly.
            val proto = CoverScheme.colorScheme(seed, vivid = false)
            org.junit.Assert.assertEquals("seed ${Integer.toHexString(seed)}: the watch's primary", old[primary], proto.primary.toArgb().toLong() and 0xFFFFFFFFL)
            // Dark: light text on a dark page, as before.
            org.junit.Assert.assertTrue("seed ${Integer.toHexString(seed)}: contrast", tone(got[surface]) < 12.0 && tone(got[roles.indexOf("onSurfaceVariant")]) > 70.0)
        }
    }

    @Test fun nothingPlayingIsGrey() {
        val got = rolesOf(null)
        // 3.9.0: the surfaces, lines and secondary roles are Kalena's calm greys; the rest, as before.
        roles.indices.forEach { i ->
            if (roles[i].startsWith("surface") || roles[i].startsWith("outline") || roles[i].contains("econdary") || roles[i] in setOf("background", "onSurface", "onSurfaceVariant", "onBackground", "inverseSurface", "inverseOnSurface"))
                org.junit.Assert.assertTrue("${roles[i]} grey", com.materialkolor.hct.Hct.fromInt(got[i].toInt()).chroma < 4.0)
            else assertEquals(roles[i], mono[i], got[i])
        }
    }

    @Test fun seedOfPixelsMatchesThePrototype() {
        val px = IntArray(4096) { if (it % 3 != 0) 0xFF2B6CB0.toInt() else 0xFFD0451B.toInt() }
        assertEquals(0xFF2B6CB0.toInt(), CoverScheme.seedOf(px))
    }

    @Test fun transparentPictureHasNoSeed() {
        assertNull(CoverScheme.seedOf(IntArray(4096) { 0x00FFFFFF }))
    }

    /**
     * A picture's colours (3.6.90, Rubén, 15-dic: «muy aleatorios y sin sentido»): the accents keep
     * the picture's own hue, none from elsewhere (with «vibrant», Parachutes' yellow gave pink).
     */
    @Test fun pictureKeepsItsHue() {
        fun hct(c: androidx.compose.ui.graphics.Color) = com.materialkolor.hct.Hct.fromInt(c.toArgb())
        fun gap(a: Double, b: Double) = kotlin.math.abs(((a - b + 540.0) % 360.0) - 180.0)
        // Parachutes' orange globe, Ed Sheeran's blue, Romance's red, 1989's beige.
        listOf(0xFFE39A2D, 0xFF2D6FB5, 0xFFB0242A, 0xFFC9B79C).forEach { seed ->
            val h = com.materialkolor.hct.Hct.fromInt(seed.toInt()).hue
            for (dark in listOf(true, false)) {
                val c = CoverScheme.colorScheme(seed.toInt(), dark = dark, picture = true)
                listOf("primary" to c.primary, "secondary" to c.secondary, "tertiary" to c.tertiary, "primaryContainer" to c.primaryContainer).forEach { (role, colour) ->
                    val x = hct(colour)
                    if (x.chroma > 8.0) org.junit.Assert.assertTrue("${Integer.toHexString(seed.toInt())} $role ${x.hue} vs $h", gap(x.hue, h) < 25.0)
                }
            }
        }
    }
}
