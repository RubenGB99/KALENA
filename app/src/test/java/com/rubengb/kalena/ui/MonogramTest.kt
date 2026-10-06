package com.rubengb.kalena.ui

import com.rubengb.kalena.ui.components.monogramOf
import org.junit.Assert.assertEquals
import org.junit.Test

class MonogramTest {

    @Test
    fun oneWordGivesOneLetter() {
        assertEquals("S", monogramOf("SALMA"))
        assertEquals("R", monogramOf("rosalía"))
    }

    @Test
    fun twoWordsGiveTwoLetters() {
        assertEquals("LÍ", monogramOf("Lola Índigo"))
        assertEquals("TA", monogramOf("Test Artist, MusicBrainz"))
    }

    @Test
    fun symbolsAreSkipped() {
        assertEquals("GD", monogramOf("(G)I-DLE"))
        assertEquals("♪", monogramOf("¿?"))
    }
}
