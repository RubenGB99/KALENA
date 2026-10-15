package com.rubengb.kalena.settings

import com.rubengb.kalena.data.fonts.LyricsFontStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** «Tipografía de las letras» (Rubén, 15-oct: his .otf files): a font known by its first bytes. */
class LyricsFontKindTest {
    @Test
    fun fontsAreKnownByTheirFirstBytes() {
        assertEquals("otf", LyricsFontStore.fontKind("OTTO".toByteArray()))
        assertEquals("ttf", LyricsFontStore.fontKind(byteArrayOf(0, 1, 0, 0)))
        assertEquals("ttf", LyricsFontStore.fontKind("true".toByteArray()))
        assertNull(LyricsFontStore.fontKind("PK\u0003\u0004".toByteArray())) // a zip (OpenOffice file)
        assertNull(LyricsFontStore.fontKind(ByteArray(2)))
    }
}
